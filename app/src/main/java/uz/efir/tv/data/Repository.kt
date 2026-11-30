package uz.efir.tv.data

import uz.efir.tv.tr

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.text.Collator
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

sealed interface LoadState {
    data object Loading : LoadState
    data object Ready : LoadState
    data class Error(val message: String) : LoadState
}

data class ScanState(
    val running: Boolean = false,
    val checked: Int = 0,
    val total: Int = 0,
    val online: Int = 0,
    val lastScan: Long = 0L,
) {
    val progress: Float get() = if (total == 0) 0f else checked.toFloat() / total
}

data class EpgState(
    val loading: Boolean = false,
    val programmes: Map<String, List<Programme>> = emptyMap(),
    val error: String? = null,
)

/** Канал разом зі статусом перевірки і робочим потоком. */
data class ChannelUi(
    val channel: Channel,
    val status: StreamStatus,
    /** Індекс потоку, який варто відтворювати першим. */
    val preferredStream: Int,
    /** Канал з'явився за останній тиждень. */
    val isNew: Boolean = false,
)

class Repository(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val prefs = Prefs(context)

    private val _load = MutableStateFlow<LoadState>(LoadState.Loading)
    val load: StateFlow<LoadState> = _load.asStateFlow()

    private val _channels = MutableStateFlow<List<Channel>>(emptyList())
    val channels: StateFlow<List<Channel>> = _channels.asStateFlow()

    /** Поточні результати: id -> індекс робочого потоку, -1 = не працює, -2 = перевіряється. */
    private val _results = MutableStateFlow<Map<String, Int>>(emptyMap())

    private val _scan = MutableStateFlow(ScanState())
    val scan: StateFlow<ScanState> = _scan.asStateFlow()

    private val _epg = MutableStateFlow(EpgState())
    val epg: StateFlow<EpgState> = _epg.asStateFlow()

    @Volatile private var meta: Map<String, ChannelMeta> = emptyMap()
    private var scanJob: Job? = null
    /** Лише одна перевірка одночасно (додаток і фонова робота не дублюють одна одну). */
    private val scanLock = Mutex()
    private var epgJob: Job? = null

    /** Усі канали зі статусом, з урахуванням налаштувань. Узбецькі канали першими. */
    private val _newIds = MutableStateFlow<Set<String>>(emptySet())

    private data class Filters(val settings: Settings, val hidden: Set<String>, val newIds: Set<String>)

    private val filters = combine(prefs.settings, prefs.hidden, _newIds) { s, h, n -> Filters(s, h, n) }

    val visible: StateFlow<List<ChannelUi>> =
        combine(_channels, _results, filters, _scan) { channels, results, f, scan ->
            val settings = f.settings
            channels.mapNotNull { ch ->
                if (ch.id in f.hidden) return@mapNotNull null
                val r = results[ch.id]
                val status = when {
                    r == null -> StreamStatus.UNKNOWN
                    r == CHECKING -> StreamStatus.CHECKING
                    r >= 0 -> StreamStatus.ONLINE
                    else -> StreamStatus.OFFLINE
                }
                val show = when {
                    settings.hideGeoBlocked && ch.geoBlocked -> false
                    !settings.onlyWorking -> true
                    status == StreamStatus.ONLINE -> true
                    // Поки йде перша перевірка і даних ще немає, не ховаємо канал зовсім:
                    // він з'явиться або зникне щойно буде перевірений.
                    status == StreamStatus.UNKNOWN && !scan.running && scan.lastScan == 0L -> true
                    else -> false
                }
                if (show) ChannelUi(ch, status, if (r != null && r >= 0) r else 0, ch.id in f.newIds) else null
            }
        }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val cacheDir = File(context.filesDir, "playlists").apply { mkdirs() }
    init { File(context.filesDir, "meta").mkdirs() }

    init {
        // Оновлюємо віджет, коли змінюються улюблені.
        scope.launch {
            prefs.favorites.collect { uz.efir.tv.widget.FavoritesWidget.refresh(context) }
        }
        val (time, cached) = prefs.readScan()
        _results.value = cached
        _scan.value = ScanState(lastScan = time, online = cached.values.count { it >= 0 })
    }

    /** Завантажує плейлисти (спершу з кешу, потім з мережі) і запускає перевірку потоків. */
    fun start(forceNetwork: Boolean = false) {
        scope.launch {
            if (_channels.value.isEmpty()) _load.value = LoadState.Loading
            val settings = prefs.settings.value
            val sources = Sources.active(settings.sourceIds)

            // 1. Миттєво показуємо кеш з минулого запуску.
            if (!forceNetwork && _channels.value.isEmpty()) {
                val cached = sources.mapNotNull { readCache(it) }
                if (cached.isNotEmpty()) {
                    setChannels(cached.flatMap { M3uParser.parse(it) })
                    _load.value = LoadState.Ready
                }
            }

            // 2. Оновлюємо з мережі.
            val texts = withContext(Dispatchers.IO) {
                sources.map { src ->
                    async {
                        try {
                            Http.getText(src.url).also { writeCache(src, it) }
                        } catch (e: Exception) {
                            Log.w(TAG, "Не вдалося завантажити ${src.url}", e)
                            readCache(src)
                        }
                    }
                }.awaitAll().filterNotNull()
            }
            if (texts.isEmpty()) {
                if (_channels.value.isEmpty()) {
                    _load.value = LoadState.Error(tr("Kanallar roʻyxatini yuklab boʻlmadi. Internetni tekshiring.", "Не удалось загрузить список каналов. Проверьте интернет."))
                }
                return@launch
            }
            val entries = texts.flatMap { M3uParser.parse(it) }
            setChannels(entries)
            _load.value = LoadState.Ready

            rescan()
            loadEpg(force = forceNetwork)
            // Регіони і позначки 18+ з API iptv-org (кешуються на тиждень).
            launch(Dispatchers.IO) {
                val m = runCatching { Metadata.load(File(context.filesDir, "meta")) }.getOrDefault(emptyMap())
                if (m.isNotEmpty()) {
                    meta = m
                    setChannels(entries)
                }
            }
        }
    }

    private fun setChannels(entries: List<M3uParser.Entry>) {
        val collator = Collator.getInstance(Locale.forLanguageTag("uz"))
        val metaNow = meta
        _channels.value = M3uParser.toChannels(entries)
            .filter { ch -> ch.categories.none { it in Categories.hidden } }
            .filter { ch -> metaNow[ch.id]?.nsfw != true }
            .map { ch ->
                val m = metaNow[ch.id]
                val local = m?.localName?.takeIf { it.isNotBlank() }
                val regions = if (ch.isLocal) (m?.regions.orEmpty() + Regions.guess(local ?: ch.name)) else emptySet()
                ch.copy(name = local ?: ch.name, latinName = ch.name, regions = regions)
            }
            .also { list -> _newIds.value = prefs.updateFirstSeen(list.map { it.id }, System.currentTimeMillis()) }
            .sortedWith(compareBy<Channel> { !it.isLocal }.thenComparator { a, b -> collator.compare(sortKey(a.name), sortKey(b.name)) })
    }

    /** Ключ сортування без початкових знаків («¡Viva» -> «Viva»). */
    private fun sortKey(name: String) = name.trimStart { !it.isLetterOrDigit() }

    /** Перевіряє всі канали і зберігає результат. Список оновлюється під час перевірки. */
    fun rescan() {
        val previous = scanJob
        previous?.cancel()
        if (_channels.value.isEmpty()) return
        scanJob = scope.launch {
            previous?.join()
            scanLock.withLock { scanLocked() }
        }
    }

    /** Завантажує канали з кешу (для фонової перевірки, коли додаток закритий). */
    suspend fun ensureLoadedFromCache() = withContext(Dispatchers.IO) {
        if (_channels.value.isNotEmpty()) return@withContext
        val settings = prefs.settings.value
        val sources = Sources.active(settings.sourceIds)
        val texts = sources.mapNotNull { src ->
            runCatching { Http.getText(src.url).also { writeCache(src, it) } }.getOrNull() ?: readCache(src)
        }
        if (texts.isNotEmpty()) setChannels(texts.flatMap { M3uParser.parse(it) })
    }

    /** Перевіряє всі канали і чекає завершення. */
    suspend fun scanNow() {
        if (scanLock.isLocked) {
            // Перевірка вже йде: просто чекаємо її завершення.
            scanLock.withLock { }
            return
        }
        scanLock.withLock { scanLocked() }
    }

    private suspend fun scanLocked() = coroutineScope {
        val channels = _channels.value
        if (channels.isEmpty()) return@coroutineScope
        var publisher: Job? = null
        try {
            val live = ConcurrentHashMap<String, Int>()
            _scan.update { it.copy(running = true, checked = 0, total = channels.size, online = 0) }
            // Канали, що працювали минулого разу, лишаються видимими, доки не перевіримо знову.
            val previous = _results.value
            _results.value = channels.associate { it.id to (previous[it.id]?.takeIf { v -> v >= 0 } ?: CHECKING) }

            // Спершу перевіряємо робочий минулого разу потік, щоб пришвидшити перевірку.
            val ordered = channels.map { ch ->
                val prev = previous[ch.id] ?: -1
                if (prev > 0 && prev < ch.streams.size) {
                    ch.copy(streams = listOf(ch.streams[prev]) + ch.streams.filterIndexed { i, _ -> i != prev })
                } else ch
            }
            val byIdOriginal = channels.associateBy { it.id }
            val byIdOrdered = ordered.associateBy { it.id }
            val base = _results.value
            // Інтерфейс оновлюємо пачками раз на пів секунди, а не після кожного каналу:
            // інакше на слабких пристроях головний потік не встигає і додаток «зависає».
            publisher = launch {
                while (isActive) {
                    delay(500)
                    publish(base, live)
                }
            }
            val result = StreamChecker.checkAll(ordered) { id, idx ->
                val original = byIdOriginal.getValue(id)
                val orderedCh = byIdOrdered.getValue(id)
                live[id] = if (idx >= 0) original.streams.indexOf(orderedCh.streams[idx]) else -1
            }
            publisher.cancel()
            val now = System.currentTimeMillis()
            val final = result.mapValues { live[it.key] ?: -1 }
            _results.value = final
            prefs.writeScan(now, final)
            _scan.update { it.copy(running = false, lastScan = now) }
        } finally {
            publisher?.cancel()
            _scan.update { it.copy(running = false) }
        }
    }

    private fun publish(base: Map<String, Int>, live: Map<String, Int>) {
        val snapshot = HashMap(live)
        _results.value = base + snapshot
        _scan.update { it.copy(checked = snapshot.size, online = snapshot.values.count { v -> v >= 0 }) }
    }

    /** Чи свіжа остання перевірка (для фонового запуску). */
    fun lastScanAge(): Long = System.currentTimeMillis() - _scan.value.lastScan

    /** Повідомлення від плеєра: потік не відтворюється або вдалося відтворити інший. */
    fun reportPlayback(channelId: String, workingIndex: Int) {
        _results.update { it + (channelId to workingIndex) }
    }

    fun loadEpg(force: Boolean = false) {
        val settings = prefs.settings.value
        if (!settings.epgEnabled || settings.epgUrls.isEmpty()) {
            _epg.value = EpgState()
            return
        }
        if (!force && (_epg.value.loading || _epg.value.programmes.isNotEmpty())) return
        epgJob?.cancel()
        epgJob = scope.launch(Dispatchers.IO) {
            _epg.update { it.copy(loading = true, error = null) }
            val channels = _channels.value
            val now = System.currentTimeMillis()
            val from = now - 6 * HOUR
            val to = now + 36 * HOUR
            val merged = HashMap<String, List<Programme>>()
            var lastError: String? = null
            for (url in settings.epgUrls) {
                try {
                    // Зберігаємо у filesDir (система не чистить), завантажуємо у тимчасовий файл
                    // і підміняємо лише після успіху: без інтернету лишається попередня програма.
                    val file = File(context.filesDir, "epg_" + url.hashCode().toUInt().toString(16))
                    if (force || !file.exists() || now - file.lastModified() > 6 * HOUR) {
                        val tmp = File(file.path + ".part")
                        try {
                            Http.open(url, connectTimeoutMs = 20_000, readTimeoutMs = 60_000).use { r ->
                                if (r.code !in 200..299) throw java.io.IOException("HTTP ${r.code}")
                                tmp.outputStream().use { out -> r.body.copyTo(out) }
                            }
                            if (!tmp.renameTo(file)) { tmp.copyTo(file, overwrite = true); tmp.delete() }
                        } catch (e: Exception) {
                            tmp.delete()
                            if (!file.exists()) throw e
                            Log.w(TAG, "EPG offline, using cached copy", e)
                        }
                    }
                    val parsed = file.inputStream().use { EpgParser.parse(it, channels, from, to) }
                    for ((id, list) in parsed) if (id !in merged) merged[id] = list
                } catch (e: Exception) {
                    Log.w(TAG, "EPG $url", e)
                    lastError = tr("Teledasturni yuklab boʻlmadi", "Не удалось загрузить телепрограмму")
                }
            }
            _epg.value = EpgState(loading = false, programmes = merged, error = if (merged.isEmpty()) lastError else null)
        }
    }

    fun channel(id: String): Channel? = _channels.value.firstOrNull { it.id == id }

    fun nowPlaying(id: String, now: Long = System.currentTimeMillis()): Programme? =
        _epg.value.programmes[id]?.firstOrNull { it.isLive(now) }

    fun upcoming(id: String, now: Long = System.currentTimeMillis()): List<Programme> =
        _epg.value.programmes[id]?.filter { it.stop > now }.orEmpty()

    private fun cacheFile(src: Source) = File(cacheDir, src.id.replace(':', '_') + ".m3u")

    private fun readCache(src: Source): String? = cacheFile(src).takeIf { it.exists() }?.readText()

    private fun writeCache(src: Source, text: String) {
        runCatching { cacheFile(src).writeText(text) }
    }

    companion object {
        private const val TAG = "EfirRepo"
        const val CHECKING = -2
        private const val HOUR = 60 * 60 * 1000L
    }
}
