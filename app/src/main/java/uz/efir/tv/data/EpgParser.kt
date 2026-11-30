package uz.efir.tv.data

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream

/**
 * Потоковий розбір телепрограми у форматі XMLTV (.xml або .xml.gz).
 * Зберігає лише передачі каналів, які є в додатку, і лише у вікні часу [from, to].
 */
object EpgParser {

    /** Повертає Map<id каналу в додатку, список передач за часом>. */
    fun parse(
        input: InputStream,
        channels: List<Channel>,
        from: Long,
        to: Long,
    ): Map<String, List<Programme>> {
        val byTvgId = HashMap<String, String>()
        val byName = HashMap<String, String>()
        for (ch in channels) {
            ch.tvgId?.let { byTvgId[it.substringBefore('@').lowercase()] = ch.id }
            byName.putIfAbsent(M3uParser.normalizeName(ch.name), ch.id)
        }

        val xmlIdToChannel = HashMap<String, String>()
        val result = HashMap<String, MutableList<Programme>>()

        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(maybeGunzip(input), "UTF-8")

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "channel" -> {
                        val xmlId = parser.getAttributeValue(null, "id").orEmpty()
                        val names = readChannelNames(parser)
                        val match = byTvgId[xmlId.substringBefore('@').lowercase()]
                            ?: names.firstNotNullOfOrNull { byName[M3uParser.normalizeName(it)] }
                        if (match != null) xmlIdToChannel[xmlId] = match
                    }
                    "programme" -> {
                        val target = xmlIdToChannel[parser.getAttributeValue(null, "channel").orEmpty()]
                        val start = parseTime(parser.getAttributeValue(null, "start"))
                        val stop = parseTime(parser.getAttributeValue(null, "stop"))
                        if (target != null && start != null && stop != null && stop > from && start < to) {
                            readProgramme(parser, start, stop)?.let { result.getOrPut(target) { ArrayList() } += it }
                        } else {
                            skip(parser)
                        }
                    }
                }
            }
            event = parser.next()
        }
        return result.mapValues { (_, list) -> list.sortedBy { it.start }.distinctBy { it.start } }
    }

    private fun maybeGunzip(input: InputStream): InputStream {
        val buffered = BufferedInputStream(input, 64 * 1024)
        buffered.mark(2)
        val b1 = buffered.read()
        val b2 = buffered.read()
        buffered.reset()
        return if (b1 == 0x1f && b2 == 0x8b) GZIPInputStream(buffered, 64 * 1024) else buffered
    }

    private fun readChannelNames(parser: XmlPullParser): List<String> {
        val names = ArrayList<String>()
        val depth = parser.depth
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == depth)) {
            if (event == XmlPullParser.START_TAG && parser.name == "display-name") {
                names += parser.nextText().trim()
            }
            event = parser.next()
        }
        return names
    }

    private val titleSeparator = Regex("\\s*[┊|]{1,2}\\s*")

    private fun readProgramme(parser: XmlPullParser, start: Long, stop: Long): Programme? {
        var title: String? = null
        var desc: String? = null
        var category: String? = null
        val depth = parser.depth
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.depth == depth)) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "title" -> if (title == null) title = parser.nextText().trim()
                    "desc" -> if (desc == null) desc = parser.nextText().trim()
                    "category" -> if (category == null) category = parser.nextText().trim()
                }
            }
            event = parser.next()
        }
        // Сайти інколи розтягують останню передачу дня на добу: такі записи не показуємо.
        if (stop - start > 8 * 60 * 60 * 1000L) return null
        // «Назва ┊ 11» -> «Назва · 11»
        val t = title?.replace(titleSeparator, " · ")?.trim(' ', '·')?.takeIf { it.isNotEmpty() } ?: return null
        return Programme(start, stop, t, desc?.takeIf { it.isNotEmpty() && !it.equals("No description available", ignoreCase = true) }, category)
    }

    private fun skip(parser: XmlPullParser) {
        if (parser.isEmptyElementTag) return
        var depth = 1
        while (depth != 0) {
            when (parser.next()) {
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_DOCUMENT -> return
            }
        }
    }

    /** XMLTV: "20261129230000 +0200" або "20261129230000". */
    fun parseTime(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        val v = value.trim()
        return try {
            if (v.length >= 20 && (v[15] == '+' || v[15] == '-')) {
                SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US).parse(v.substring(0, 20))?.time
            } else {
                SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
                    .parse(v.take(14))?.time
            }
        } catch (e: Exception) {
            null
        }
    }
}
