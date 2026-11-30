package uz.efir.tv.data

import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

object Http {
    const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    class Response(val code: Int, val contentType: String?, val body: InputStream, private val conn: HttpURLConnection) :
        AutoCloseable {
        override fun close() {
            runCatching { body.close() }
            conn.disconnect()
        }
    }

    /**
     * Відкриває з'єднання і сам проходить редиректи, зокрема http -> https,
     * які HttpURLConnection за замовчуванням не виконує.
     */
    fun open(
        url: String,
        userAgent: String? = null,
        referrer: String? = null,
        connectTimeoutMs: Int = 15_000,
        readTimeoutMs: Int = 30_000,
        maxRedirects: Int = 5,
    ): Response {
        var current = url
        repeat(maxRedirects + 1) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", userAgent ?: DEFAULT_USER_AGENT)
                setRequestProperty("Accept", "*/*")
                if (referrer != null) setRequestProperty("Referer", referrer)
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) throw IOException("Редирект без адреси")
                current = URL(URL(current), location).toString()
                return@repeat
            }
            val body = if (code in 200..299) conn.inputStream else (conn.errorStream ?: java.io.ByteArrayInputStream(ByteArray(0)))
            return Response(code, conn.contentType, body, conn)
        }
        throw IOException("Забагато редиректів")
    }

    /** Текст за адресою; при тимчасовому збої мережі пробує ще двічі. */
    fun getText(url: String): String {
        var last: IOException? = null
        repeat(3) { attempt ->
            try {
                return open(url).use { r ->
                    if (r.code !in 200..299) throw IOException("HTTP ${r.code}")
                    r.body.bufferedReader(Charsets.UTF_8).readText()
                }
            } catch (e: IOException) {
                last = e
                if (e.message?.startsWith("HTTP 4") == true) throw e
                Thread.sleep(800L * (attempt + 1))
            }
        }
        throw last ?: IOException("Помилка мережі")
    }
}
