package uz.efir.tv.data

import android.util.JsonReader
import android.util.JsonToken
import java.io.File
import java.io.InputStreamReader

/** Додаткові дані з API iptv-org: регіони мовлення і позначка 18+. */
data class ChannelMeta(val localName: String?, val regions: Set<String>, val nsfw: Boolean)

object Metadata {
    private const val API = "https://iptv-org.github.io/api"
    private const val MAX_AGE = 7L * 24 * 60 * 60 * 1000

    private val cyrillic = Regex("[\\u0400-\\u04FF]")
    private val englishWords = Regex(
        "\\b(international|news|music|kids|sport|sports|movie|movies|cinema|life|world|travel|fashion|business|comedy|family|star|show|live|club|hits|channel)\\b",
        RegexOption.IGNORE_CASE,
    )

    /** Повертає дані для каналів з ключем M3uParser.channelKey (наприклад "1plus1ukraina.ua"). */
    fun load(dir: File, force: Boolean = false): Map<String, ChannelMeta> {
        val channelsFile = fetch(dir, "channels.json", force)
        val feedsFile = fetch(dir, "feeds.json", force)
        val names = HashMap<String, Pair<String?, Boolean>>()
        channelsFile?.let { f ->
            readArray(f) { r ->
                var id: String? = null
                var name: String? = null
                var country: String? = null
                var nsfw = false
                val alt = ArrayList<String>()
                r.beginObject()
                while (r.hasNext()) {
                    when (r.nextName()) {
                        "id" -> id = r.nextStringOrNull()
                        "name" -> name = r.nextStringOrNull()
                        "country" -> country = r.nextStringOrNull()
                        "is_nsfw" -> nsfw = if (r.peek() == JsonToken.BOOLEAN) r.nextBoolean() else { r.skipValue(); false }
                        "alt_names" -> if (r.peek() == JsonToken.BEGIN_ARRAY) {
                            r.beginArray()
                            while (r.hasNext()) r.nextStringOrNull()?.let { alt += it }
                            r.endArray()
                        } else r.skipValue()
                        else -> r.skipValue()
                    }
                }
                r.endObject()
                if (id != null && (country == "UZ" || nsfw)) {
                    // Узбецькі назви в каталозі вже латиницею, тож назву з плейлиста не замінюємо.
                    names[id.lowercase()] = null to nsfw
                }
            }
        }
        val regions = HashMap<String, MutableSet<String>>()
        feedsFile?.let { f ->
            readArray(f) { r ->
                var channel: String? = null
                val areas = ArrayList<String>()
                r.beginObject()
                while (r.hasNext()) {
                    when (r.nextName()) {
                        "channel" -> channel = r.nextStringOrNull()
                        "broadcast_area" -> if (r.peek() == JsonToken.BEGIN_ARRAY) {
                            r.beginArray()
                            while (r.hasNext()) r.nextStringOrNull()?.let { areas += it }
                            r.endArray()
                        } else r.skipValue()
                        else -> r.skipValue()
                    }
                }
                r.endObject()
                val ch = channel?.lowercase()
                if (ch != null && ch.endsWith(".uz")) {
                    val subs = areas.filter { it.startsWith("s/UZ-") }.map { it.removePrefix("s/") }
                    if (subs.isNotEmpty()) regions.getOrPut(ch) { HashSet() } += subs
                }
            }
        }
        val keys = names.keys + regions.keys
        return keys.associateWith { k ->
            ChannelMeta(names[k]?.first, regions[k].orEmpty(), names[k]?.second ?: false)
        }
    }

    private fun fetch(dir: File, name: String, force: Boolean): File? {
        val file = File(dir, name)
        if (!force && file.exists() && System.currentTimeMillis() - file.lastModified() < MAX_AGE) return file
        return try {
            val tmp = File(dir, "$name.tmp")
            Http.open("$API/$name", connectTimeoutMs = 20_000, readTimeoutMs = 60_000).use { r ->
                if (r.code !in 200..299) throw java.io.IOException("HTTP ${r.code}")
                tmp.outputStream().use { r.body.copyTo(it) }
            }
            tmp.renameTo(file)
            file
        } catch (e: Exception) {
            if (file.exists()) file else null
        }
    }

    private fun readArray(file: File, item: (JsonReader) -> Unit) {
        try {
            JsonReader(InputStreamReader(file.inputStream().buffered(64 * 1024), Charsets.UTF_8)).use { r ->
                r.beginArray()
                while (r.hasNext()) item(r)
                r.endArray()
            }
        } catch (e: Exception) {
            android.util.Log.w("EfirMeta", "Не вдалося прочитати ${file.name}", e)
        }
    }

    private fun JsonReader.nextStringOrNull(): String? =
        if (peek() == JsonToken.NULL) { nextNull(); null } else nextString()
}
