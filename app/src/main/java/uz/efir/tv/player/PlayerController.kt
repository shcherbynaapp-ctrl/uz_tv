package uz.efir.tv.player

import uz.efir.tv.tr

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import uz.efir.tv.EfirApp
import uz.efir.tv.data.Channel
import uz.efir.tv.data.Http
import uz.efir.tv.data.Stream

/**
 * Керує ExoPlayer: вмикає канал, при помилці перемикається на резервний потік,
 * а якщо жоден не працює, повідомляє про це.
 */
@OptIn(UnstableApi::class)
class PlayerController(private val context: Context, val playlist: List<String>, startId: String) {

    var index by mutableIntStateOf(playlist.indexOf(startId).coerceAtLeast(0))
        private set
    var buffering by mutableStateOf(true)
        private set
    var playing by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var streamIndex by mutableIntStateOf(0)
        private set
    var resolution by mutableStateOf("")
        private set

    val channelId: String get() = playlist.getOrElse(index) { playlist.first() }
    val channel: Channel? get() = EfirApp.repo.channel(channelId)

    private var triedAsHls = false
    /** Скільки разів поспіль перепідключались до поточного потоку. */
    private var sameStreamRetries = 0
    /** Чи вже грав цей канал у цьому сеансі (тоді збій скоріше тимчасовий). */
    private var hadPlayback = false
    /** Скільки разів пройшли всі потоки по колу. */
    private var rounds = 0

    private val main = Handler(Looper.getMainLooper())
    private val stallWatchdog = Runnable {
        // Буферизація зависла: вважаємо потік несправним і йдемо далі.
        if (player.playbackState == Player.STATE_BUFFERING) {
            handleError(PlaybackException("stall", null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT))
        }
    }
    private val retryRunnable = Runnable { reloadCurrent() }

    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            // Інтернет повернувся: якщо канал упав, автоматично вмикаємо його знову.
            main.post { if (error != null) { rounds = 0; playCurrent(streamIndex) } }
        }
    }

    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(12_000, 45_000, 1_500, 3_500)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build(),
        )
        .build()
        .apply {
            setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                true,
            )
            setHandleAudioBecomingNoisy(true)
            playWhenReady = true
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    buffering = state == Player.STATE_BUFFERING
                    main.removeCallbacks(stallWatchdog)
                    if (state == Player.STATE_BUFFERING) main.postDelayed(stallWatchdog, STALL_MS)
                    if (state == Player.STATE_READY) {
                        error = null
                        hadPlayback = true
                        sameStreamRetries = 0
                        rounds = 0
                        EfirApp.repo.reportPlayback(channelId, streamIndex)
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    playing = isPlaying
                }

                override fun onVideoSizeChanged(size: androidx.media3.common.VideoSize) {
                    this@PlayerController.resolution = if (size.height > 0) "${size.height}p" else ""
                }

                override fun onPlayerError(e: PlaybackException) = handleError(e)
            })
        }

    init {
        runCatching { connectivity?.registerDefaultNetworkCallback(networkCallback) }
        playCurrent()
    }

    private fun online(): Boolean {
        val cm = connectivity ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun reloadCurrent() {
        val ch = channel ?: return
        ch.streams.getOrNull(streamIndex)?.let { load(it, forceHls = triedAsHls) }
    }

    fun playCurrent(startStream: Int? = null) {
        val ch = channel
        if (ch == null || ch.streams.isEmpty()) {
            error = tr("Kanal mavjud emas", "Канал недоступен")
            return
        }
        error = null
        triedAsHls = false
        sameStreamRetries = 0
        main.removeCallbacks(retryRunnable)
        if (startStream == null) { hadPlayback = false; rounds = 0 }
        val preferred = startStream
            ?: EfirApp.repo.visible.value.firstOrNull { it.channel.id == ch.id }?.preferredStream
            ?: 0
        streamIndex = preferred.coerceIn(0, ch.streams.lastIndex)
        EfirApp.repo.prefs.addRecent(ch.id)
        load(ch.streams[streamIndex], forceHls = false)
    }

    private fun load(stream: Stream, forceHls: Boolean) {
        if (stream.isYouTube) {
            // Офіційний ефір на YouTube відтворюємо в застосунку YouTube (або в браузері).
            player.stop()
            buffering = false
            runCatching {
                context.startActivity(
                    android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(stream.url))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            error = tr("Kanal YouTube’da ochildi", "Канал открыт в YouTube")
            return
        }
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(stream.userAgent ?: Http.DEFAULT_USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
        stream.referrer?.let { http.setDefaultRequestProperties(mapOf("Referer" to it)) }

        val url = stream.url
        val mime = when {
            forceHls || url.contains(".m3u8", ignoreCase = true) -> MimeTypes.APPLICATION_M3U8
            url.contains(".mpd", ignoreCase = true) -> MimeTypes.APPLICATION_MPD
            else -> null
        }
        val item = MediaItem.Builder().setUri(url).apply { if (mime != null) setMimeType(mime) }.build()
        val source = DefaultMediaSourceFactory(http)
            // Окремі сегменти HLS інколи не віддаються з першого разу: пробуємо кілька разів.
            .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(6))
            .createMediaSource(item)
        buffering = true
        player.setMediaSource(source)
        player.prepare()
        player.play()
    }

    private fun handleError(e: PlaybackException) {
        main.removeCallbacks(stallWatchdog)
        val ch = channel ?: return
        // Немає інтернету: не перебираємо потоки, а чекаємо на з'єднання.
        if (!online()) {
            buffering = false
            error = tr("Internet yoʻq. Aloqa tiklangach, kanal oʻzi yoqiladi", "Нет интернета. Канал включится сам, как только соединение вернётся")
            return
        }
        val stream = ch.streams.getOrNull(streamIndex)
        // Багато потоків без розширення .m3u8 насправді HLS: пробуємо ще раз як HLS.
        if (stream != null && !triedAsHls && !stream.url.contains(".m3u8", true) && !stream.url.contains(".mpd", true)) {
            triedAsHls = true
            load(stream, forceHls = true)
            return
        }
        if (e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            player.seekToDefaultPosition()
            player.prepare()
            return
        }
        // Потік уже грав і обірвався: кілька разів перепідключаємось до нього ж.
        if (hadPlayback && sameStreamRetries < 3) {
            sameStreamRetries++
            buffering = true
            main.postDelayed(retryRunnable, 1_000L shl (sameStreamRetries - 1))
            return
        }
        // Пробуємо наступний резервний потік.
        if (streamIndex < ch.streams.lastIndex) {
            sameStreamRetries = 0
            streamIndex++
            triedAsHls = false
            load(ch.streams[streamIndex], forceHls = false)
            return
        }
        // Канал щойно грав: пройдемо всі потоки ще раз, перш ніж здатися.
        if (hadPlayback && rounds < 1) {
            rounds++
            streamIndex = 0
            sameStreamRetries = 0
            triedAsHls = false
            load(ch.streams[0], forceHls = false)
            return
        }
        EfirApp.repo.reportPlayback(ch.id, -1)
        buffering = false
        error = tr("Kanal hozir efirda emas", "Канал сейчас не транслируется")
    }

    fun retry() = playCurrent(0)

    fun next() = switchTo(index + 1)
    fun previous() = switchTo(index - 1)

    fun switchTo(newIndex: Int) {
        if (playlist.isEmpty()) return
        index = ((newIndex % playlist.size) + playlist.size) % playlist.size
        playCurrent()
    }

    fun switchToId(id: String) {
        val i = playlist.indexOf(id)
        if (i >= 0) switchTo(i)
    }

    fun togglePlay() {
        if (player.isPlaying) player.pause() else {
            // Для прямого ефіру після паузи повертаємось до "живої" точки.
            if (player.isCurrentMediaItemLive) player.seekToDefaultPosition()
            player.play()
        }
    }

    fun release() {
        main.removeCallbacksAndMessages(null)
        runCatching { connectivity?.unregisterNetworkCallback(networkCallback) }
        player.release()
    }

    private companion object {
        const val STALL_MS = 20_000L
    }
}
