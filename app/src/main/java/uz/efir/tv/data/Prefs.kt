package uz.efir.tv.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class Settings(
    val sourceIds: Set<String> = Sources.defaults.map { it.id }.toSet(),
    val onlyWorking: Boolean = true,
    val hideGeoBlocked: Boolean = false,
    val epgUrls: List<String> = DEFAULT_EPG,
    val epgEnabled: Boolean = true,
    val myRegion: String? = null,
    /** Одразу відкривати плеєр на весь екран. */
    val fullscreenOnOpen: Boolean = false,
    /** Після запуску автоматично вмикати останній канал. */
    val autoplayLast: Boolean = false,
    /** Перевіряти канали у фоні кожні кілька годин. */
    val backgroundCheck: Boolean = true,
) {
    companion object {
        /** Публічні джерела телепрограми у форматі XMLTV. Можна змінити в налаштуваннях. */
        val DEFAULT_EPG = listOf(
            // Збирається щодня GitHub Actions у цьому ж репозиторії (tools/epg).
            "https://raw.githubusercontent.com/shcherbynaapp-ctrl/uz_tv/HEAD/epg/guide.xml.gz",
        )
    }
}

data class Reminder(val channelId: String, val channelName: String, val start: Long, val title: String) {
    val key: String get() = "$channelId|$start"
}

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("efir", Context.MODE_PRIVATE)

    private val _favorites = MutableStateFlow(readList(KEY_FAV))
    val favorites: StateFlow<List<String>> = _favorites.asStateFlow()

    private val _recents = MutableStateFlow(readList(KEY_RECENT))
    val recents: StateFlow<List<String>> = _recents.asStateFlow()

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private val _hidden = MutableStateFlow(readList(KEY_HIDDEN).toSet())
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()

    fun setHidden(id: String, hide: Boolean) {
        val s = if (hide) _hidden.value + id else _hidden.value - id
        _hidden.value = s
        writeList(KEY_HIDDEN, s.toList())
    }

    /** Нагадування про передачі: ключ "id каналу|початок". */
    private val _reminders = MutableStateFlow(readReminders())
    val reminders: StateFlow<Map<String, Reminder>> = _reminders.asStateFlow()

    fun putReminder(r: Reminder) {
        _reminders.value = _reminders.value + (r.key to r)
        writeReminders()
    }

    fun removeReminder(key: String) {
        _reminders.value = _reminders.value - key
        writeReminders()
    }

    /** Прибирає нагадування про передачі, що вже почалися. */
    fun pruneReminders(now: Long) {
        val kept = _reminders.value.filterValues { it.start > now - 60_000 }
        if (kept.size != _reminders.value.size) {
            _reminders.value = kept
            writeReminders()
        }
    }

    private fun readReminders(): Map<String, Reminder> = try {
        val a = JSONArray(sp.getString(KEY_REMINDERS, "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }.map {
            Reminder(it.getString("c"), it.getString("n"), it.getLong("s"), it.getString("t"))
        }.associateBy { it.key }
    } catch (e: Exception) {
        emptyMap()
    }

    private fun writeReminders() {
        val a = JSONArray()
        for (r in _reminders.value.values) {
            a.put(JSONObject().put("c", r.channelId).put("n", r.channelName).put("s", r.start).put("t", r.title))
        }
        sp.edit().putString(KEY_REMINDERS, a.toString()).apply()
    }

    /**
     * Час, коли канал уперше з'явився. Повертає id каналів, що з'явились за останні 7 днів.
     * При першому запуску всі канали вважаються "старими".
     */
    fun updateFirstSeen(ids: Collection<String>, now: Long): Set<String> {
        val raw = sp.getString(KEY_FIRST_SEEN, null)
        val firstRun = raw == null
        val map = HashMap<String, Long>()
        if (raw != null) runCatching {
            val o = JSONObject(raw)
            for (k in o.keys()) map[k] = o.getLong(k)
        }
        var changed = false
        for (id in ids) if (id !in map) { map[id] = if (firstRun) 0L else now; changed = true }
        if (changed) sp.edit().putString(KEY_FIRST_SEEN, JSONObject(map as Map<*, *>).toString()).apply()
        val week = 7L * 24 * 60 * 60 * 1000
        return map.filterValues { it > 0 && now - it < week }.keys
    }

    fun toggleFavorite(id: String) {
        val list = _favorites.value.toMutableList()
        if (!list.remove(id)) list.add(0, id)
        _favorites.value = list
        writeList(KEY_FAV, list)
    }

    fun moveFavorite(from: Int, to: Int) {
        val list = _favorites.value.toMutableList()
        if (from !in list.indices || to !in list.indices) return
        list.add(to, list.removeAt(from))
        _favorites.value = list
        writeList(KEY_FAV, list)
    }

    fun addRecent(id: String) {
        val list = _recents.value.toMutableList()
        list.remove(id)
        list.add(0, id)
        val trimmed = list.take(20)
        _recents.value = trimmed
        writeList(KEY_RECENT, trimmed)
    }

    fun clearRecents() {
        _recents.value = emptyList()
        writeList(KEY_RECENT, emptyList())
    }

    fun updateSettings(transform: (Settings) -> Settings) {
        val s = transform(_settings.value)
        _settings.value = s
        sp.edit()
            .putString(KEY_SOURCES, JSONArray(s.sourceIds.toList()).toString())
            .putBoolean(KEY_ONLY_WORKING, s.onlyWorking)
            .putBoolean(KEY_HIDE_GEO, s.hideGeoBlocked)
            .putString(KEY_EPG_URLS, JSONArray(s.epgUrls).toString())
            .putBoolean(KEY_EPG_ENABLED, s.epgEnabled)
            .putString(KEY_REGION, s.myRegion)
            .putBoolean(KEY_FULLSCREEN, s.fullscreenOnOpen)
            .putBoolean(KEY_AUTOPLAY, s.autoplayLast)
            .putBoolean(KEY_BG_CHECK, s.backgroundCheck)
            .apply()
    }

    /** Результати останньої перевірки: id каналу -> індекс робочого потоку (-1 = не працює). */
    fun readScan(): Pair<Long, Map<String, Int>> {
        val raw = sp.getString(KEY_SCAN, null) ?: return 0L to emptyMap()
        return try {
            val o = JSONObject(raw)
            val map = o.getJSONObject("r")
            val result = HashMap<String, Int>()
            for (k in map.keys()) result[k] = map.getInt(k)
            o.getLong("t") to result
        } catch (e: Exception) {
            0L to emptyMap()
        }
    }

    fun writeScan(time: Long, results: Map<String, Int>) {
        val o = JSONObject().put("t", time).put("r", JSONObject(results as Map<*, *>))
        sp.edit().putString(KEY_SCAN, o.toString()).apply()
    }

    private fun readSettings(): Settings {
        val d = Settings()
        return Settings(
            sourceIds = sp.getString(KEY_SOURCES, null)?.let { parseArray(it).toSet() } ?: d.sourceIds,
            onlyWorking = sp.getBoolean(KEY_ONLY_WORKING, d.onlyWorking),
            hideGeoBlocked = sp.getBoolean(KEY_HIDE_GEO, d.hideGeoBlocked),
            epgUrls = sp.getString(KEY_EPG_URLS, null)?.let { parseArray(it) } ?: d.epgUrls,
            epgEnabled = sp.getBoolean(KEY_EPG_ENABLED, d.epgEnabled),
            myRegion = sp.getString(KEY_REGION, null),
            fullscreenOnOpen = sp.getBoolean(KEY_FULLSCREEN, d.fullscreenOnOpen),
            autoplayLast = sp.getBoolean(KEY_AUTOPLAY, d.autoplayLast),
            backgroundCheck = sp.getBoolean(KEY_BG_CHECK, d.backgroundCheck),
        )
    }

    private fun readList(key: String): List<String> = sp.getString(key, null)?.let { parseArray(it) } ?: emptyList()

    private fun writeList(key: String, list: List<String>) {
        sp.edit().putString(key, JSONArray(list).toString()).apply()
    }

    private fun parseArray(raw: String): List<String> = try {
        val a = JSONArray(raw)
        List(a.length()) { a.getString(it) }
    } catch (e: Exception) {
        emptyList()
    }

    private companion object {
        const val KEY_FAV = "favorites"
        const val KEY_RECENT = "recents"
        const val KEY_SOURCES = "sources"
        const val KEY_ONLY_WORKING = "only_working"
        const val KEY_HIDE_GEO = "hide_geo"
        const val KEY_EPG_URLS = "epg_urls_v2"
        const val KEY_REGION = "my_region"
        const val KEY_FULLSCREEN = "fullscreen_on_open"
        const val KEY_AUTOPLAY = "autoplay_last"
        const val KEY_BG_CHECK = "background_check"
        const val KEY_HIDDEN = "hidden"
        const val KEY_FIRST_SEEN = "first_seen"
        const val KEY_REMINDERS = "reminders"
        const val KEY_EPG_ENABLED = "epg_enabled"
        const val KEY_SCAN = "scan"
    }
}
