package uz.efir.tv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.URL

/**
 * Перевіряє, чи потік справді віддає відео.
 *
 * Для HLS: завантажує плейлист, якщо це головний плейлист — переходить до першої якості,
 * потім завантажує початок першого відеосегмента. Канал вважається робочим, лише якщо
 * сегмент віддав дані, а не сторінку з помилкою.
 */
object StreamChecker {

    private class Fetched(val code: Int, val contentType: String, val bytes: ByteArray) {
        val text: String get() = String(bytes, Charsets.UTF_8)
    }

    private fun fetch(url: String, stream: Stream, limit: Int, timeoutMs: Int): Fetched? = try {
        Http.open(url, userAgent = stream.userAgent, referrer = stream.referrer, connectTimeoutMs = timeoutMs, readTimeoutMs = timeoutMs)
            .use { r ->
                val buf = ByteArray(limit)
                var read = 0
                if (r.code in 200..299) {
                    while (read < limit) {
                        val n = r.body.read(buf, read, limit - read)
                        if (n <= 0) break
                        read += n
                    }
                }
                Fetched(r.code, r.contentType.orEmpty().lowercase(), buf.copyOf(read))
            }
    } catch (e: Exception) {
        null
    }

    private fun isPlaylist(f: Fetched) = f.text.trimStart('﻿', ' ', '\n', '\r').startsWith("#EXTM3U")

    /** Перший рядок-посилання після тегу [after] (або будь-який, якщо тег null). */
    private fun firstUri(playlist: String, after: String?): String? {
        var armed = after == null
        for (raw in playlist.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#")) {
                if (after != null && line.startsWith(after)) armed = true
                continue
            }
            if (armed) return line
        }
        return null
    }

    private fun resolve(base: String, ref: String): String = URL(URL(base), ref).toString()

    fun check(stream: Stream, timeoutMs: Int = 8_000): Boolean {
        val first = fetch(stream.url, stream, 64 * 1024, timeoutMs) ?: return false
        if (first.code !in 200..299 || first.bytes.isEmpty()) return false
        if (!isPlaylist(first)) {
            // Не HLS: приймаємо будь-які двійкові дані, але не HTML-сторінку.
            return "text/html" !in first.contentType && !first.text.trimStart().startsWith("<")
        }
        var playlistUrl = stream.url
        var playlist = first.text
        // Головний плейлист: беремо першу якість.
        if (playlist.contains("#EXT-X-STREAM-INF")) {
            val variant = firstUri(playlist, "#EXT-X-STREAM-INF") ?: return false
            playlistUrl = resolve(playlistUrl, variant)
            val media = fetch(playlistUrl, stream, 64 * 1024, timeoutMs) ?: return false
            if (media.code !in 200..299 || !isPlaylist(media)) return false
            playlist = media.text
        }
        // Плейлист без сегментів означає, що ефір зараз не йде.
        val segment = firstUri(playlist, null) ?: return false
        val seg = fetch(resolve(playlistUrl, segment), stream, 2048, timeoutMs) ?: return false
        return seg.code in 200..299 && seg.bytes.size >= 188 && "text/html" !in seg.contentType
    }

    suspend fun checkAll(
        channels: List<Channel>,
        parallelism: Int = 16,
        onResult: (channelId: String, workingStreamIndex: Int) -> Unit,
    ): Map<String, Int> = withContext(Dispatchers.IO) {
        val semaphore = Semaphore(parallelism)
        coroutineScope {
            channels.map { ch ->
                async {
                    semaphore.withPermit {
                        val idx = ch.streams.indexOfFirst { check(it) }
                        onResult(ch.id, idx)
                        ch.id to idx
                    }
                }
            }.awaitAll().toMap()
        }
    }
}
