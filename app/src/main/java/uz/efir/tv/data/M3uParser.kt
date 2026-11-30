package uz.efir.tv.data

import uz.efir.tv.tr

/**
 * Розбір плейлистів M3U у форматі iptv-org:
 *
 * #EXTINF:-1 tvg-id="1Plus1Ukraina.ua@SD" tvg-logo="https://..." group-title="General",1+1 Україна (1080p) [Geo-blocked]
 * #EXTVLCOPT:http-user-agent=Mozilla/5.0 ...
 * #EXTVLCOPT:http-referrer=https://...
 * https://example.com/live/playlist.m3u8
 */
object M3uParser {
    private val attrRegex = Regex("""([\w-]+)="([^"]*)"""")
    private val labelRegex = Regex("""\[([^\]]+)]""")
    private val qualityRegex = Regex("""\((\d{3,4}[pi])\)""")

    data class Entry(
        val tvgId: String?,
        val name: String,
        val logo: String?,
        val groups: List<String>,
        val stream: Stream,
    )

    fun parse(text: String): List<Entry> {
        val out = ArrayList<Entry>()
        var info: String? = null
        var userAgent: String? = null
        var referrer: String? = null

        for (raw in text.lineSequence()) {
            val line = raw.trim()
            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    info = line
                    userAgent = null
                    referrer = null
                }
                line.startsWith("#EXTVLCOPT:http-user-agent=", ignoreCase = true) ->
                    userAgent = line.substringAfter('=').trim().ifEmpty { null }
                line.startsWith("#EXTVLCOPT:http-referrer=", ignoreCase = true) ->
                    referrer = line.substringAfter('=').trim().ifEmpty { null }
                line.isEmpty() || line.startsWith("#") -> Unit
                else -> {
                    val current = info
                    if (current != null && (line.startsWith("http://") || line.startsWith("https://"))) {
                        out += parseEntry(current, line, userAgent, referrer)
                    }
                    info = null
                    userAgent = null
                    referrer = null
                }
            }
        }
        return out
    }

    private fun parseEntry(info: String, url: String, userAgent: String?, referrer: String?): Entry {
        // Атрибути йдуть до коми, після якої назва. Назва може містити коми, тому шукаємо
        // першу кому після останньої лапки атрибутів.
        val lastQuote = info.lastIndexOf('"')
        val header = if (lastQuote >= 0) info.substring(0, lastQuote + 1) else info.substringBefore(',')
        val rawTitle = if (lastQuote >= 0) info.substring(lastQuote + 1).substringAfter(',', "")
        else info.substringAfter(',', "")

        val attrs = attrRegex.findAll(header).associate { it.groupValues[1].lowercase() to it.groupValues[2] }

        val labels = labelRegex.findAll(rawTitle).map { it.groupValues[1].trim() }.toList()
        val quality = qualityRegex.find(rawTitle)?.groupValues?.get(1)
        val name = rawTitle
            .replace(labelRegex, "")
            .replace(qualityRegex, "")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifEmpty { attrs["tvg-name"] ?: tr("Nomsiz", "Без названия") }

        val groups = attrs["group-title"].orEmpty()
            .split(';')
            .map { Categories.normalize(it) }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf("undefined") }

        return Entry(
            tvgId = attrs["tvg-id"]?.takeIf { it.isNotBlank() },
            name = name,
            logo = attrs["tvg-logo"]?.takeIf { it.isNotBlank() },
            groups = groups,
            stream = Stream(
                url = url,
                quality = quality,
                labels = labels,
                userAgent = userAgent ?: attrs["http-user-agent"],
                referrer = referrer ?: attrs["http-referrer"],
            ),
        )
    }

    /** Групує записи з однаковим каналом в один канал з кількома потоками. */
    fun toChannels(entries: List<Entry>): List<Channel> {
        val byKey = LinkedHashMap<String, MutableList<Entry>>()
        for (e in entries) {
            val key = channelKey(e.tvgId, e.name)
            byKey.getOrPut(key) { ArrayList() } += e
        }
        return byKey.map { (key, list) ->
            val first = list.first()
            val streams = list.map { it.stream }
                .distinctBy { it.url }
                // YouTube завжди останнім: він відкривається в іншому застосунку.
                .sortedWith(compareBy<Stream> { it.isYouTube }
                    .thenBy { "Geo-blocked" in it.labels }
                    .thenBy { "Not 24/7" in it.labels }
                    .thenByDescending { qualityRank(it.quality) })
            Channel(
                id = key,
                tvgId = first.tvgId,
                name = list.minByOrNull { it.name.length }?.name ?: first.name,
                logo = list.firstNotNullOfOrNull { it.logo },
                categories = list.flatMap { it.groups }.distinct(),
                streams = streams,
                country = first.tvgId?.let { countryOf(it) },
            )
        }
    }

    /** "1Plus1Ukraina.ua@SD" -> "1plus1ukraina.ua"; без tvg-id використовуємо назву. */
    fun channelKey(tvgId: String?, name: String): String =
        tvgId?.substringBefore('@')?.lowercase()?.takeIf { it.isNotBlank() }
            ?: ("name:" + normalizeName(name))

    fun countryOf(tvgId: String): String? =
        tvgId.substringBefore('@').substringAfterLast('.', "").lowercase().takeIf { it.length == 2 }

    fun normalizeName(name: String): String =
        name.lowercase()
            .replace(Regex("""\b(hd|fhd|uhd|sd|4k|tv|тв|channel|канал|телеканал|telekanali)\b"""), "")
            .replace(Regex("""[^\p{L}\p{N}]"""), "")

    private fun qualityRank(q: String?): Int = q?.dropLast(1)?.toIntOrNull() ?: 0
}
