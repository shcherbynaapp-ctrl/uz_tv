package uz.efir.tv.data

import uz.efir.tv.tr

/** Один потік (посилання) каналу. У каналу може бути кілька резервних потоків. */
data class Stream(
    val url: String,
    val quality: String? = null,
    val labels: List<String> = emptyList(),
    val userAgent: String? = null,
    val referrer: String? = null,
) {
    /** Прямий ефір на офіційному YouTube-каналі: відкривається в застосунку YouTube. */
    val isYouTube: Boolean get() = url.contains("youtube.com/", ignoreCase = true) || url.contains("youtu.be/", ignoreCase = true)
}

data class Channel(
    /** Стабільний ідентифікатор: tvg-id з плейлиста або нормалізована назва. */
    val id: String,
    val tvgId: String?,
    val name: String,
    val logo: String?,
    val categories: List<String>,
    val streams: List<Stream>,
    /** Код країни з tvg-id (наприклад "ua"), якщо є. */
    val country: String?,
    /** Назва з плейлиста (зазвичай латиницею). */
    val latinName: String = name,
    /** Області мовлення ("UA-56"). Порожньо для загальнонаціональних. */
    val regions: Set<String> = emptySet(),
) {
    /** Узбецький канал (tvg-id закінчується на .uz). */
    val isLocal: Boolean get() = country == "uz"
    val geoBlocked: Boolean get() = streams.all { "Geo-blocked" in it.labels }
    /** Державні канали НТРК Узбекистану (загальнонаціональні). */
    val isPublic: Boolean get() = id in STATE_IDS || latinName.contains("MTRK", ignoreCase = true)
    val isRegional: Boolean get() = regions.isNotEmpty()
    val bestQuality: Int get() = streams.maxOfOrNull { it.quality?.dropLast(1)?.toIntOrNull() ?: 0 } ?: 0

    companion object {
        val STATE_IDS = setOf(
            "ozbekiston.uz", "ozbekiston24.uz", "yoshlar.uz", "toshkent.uz", "sport.uz", "futboltv.uz",
            "madaniyatvamarifat.uz", "dunyoboylab.uz", "bolajon.uz", "navo.uz", "mahalla.uz",
            "ozbekistontarixi.uz", "kinoteatr.uz", "oilaviy.uz",
        )
    }
}

enum class StreamStatus { UNKNOWN, CHECKING, ONLINE, OFFLINE }

data class Programme(
    val start: Long,
    val stop: Long,
    val title: String,
    val description: String?,
    val category: String?,
) {
    fun isLive(now: Long) = now in start until stop
    fun progress(now: Long): Float =
        if (stop <= start) 0f else ((now - start).toFloat() / (stop - start)).coerceIn(0f, 1f)
}

/** Джерело каналів: країна, мова або категорія з iptv-org. */
data class Source(val id: String, val title: String, val url: String)

object Sources {
    private const val BASE = "https://iptv-org.github.io/iptv"

    fun country(code: String, uz: String, ru: String) =
        Source("country:$code", tr(uz, ru), "$BASE/countries/${code.lowercase()}.m3u")

    val uzbekistan = country("uz", "Oʻzbekiston", "Узбекистан")
    val uzbekLanguage = Source("lang:uzb", tr("Oʻzbek tilida", "На узбекском языке"), "$BASE/languages/uzb.m3u")

    /** Додаткові країни, які можна ввімкнути в налаштуваннях. */
    val optional: List<Source> = listOf(
        country("kz", "Qozogʻiston", "Казахстан"),
        country("kg", "Qirgʻiziston", "Киргизия"),
        country("tj", "Tojikiston", "Таджикистан"),
        country("tm", "Turkmaniston", "Туркмения"),
        country("az", "Ozarbayjon", "Азербайджан"),
        country("tr", "Turkiya", "Турция"),
        country("ru", "Rossiya", "Россия"),
        country("ae", "BAA", "ОАЭ"),
        country("us", "AQSH", "США"),
        country("uk", "Buyuk Britaniya", "Великобритания"),
        country("de", "Germaniya", "Германия"),
        country("fr", "Fransiya", "Франция"),
        Source("country:int", tr("Xalqaro", "Международные"), "$BASE/countries/int.m3u"),
    )

    val defaults = listOf(uzbekistan, uzbekLanguage)
    val all = defaults + optional

    /**
     * Додаткові і резервні потоки узбецьких каналів (оновлюються щоночі в цьому ж репозиторії).
     * Завжди ввімкнені і не залежать від налаштувань.
     */
    val extra = Source(
        "extra:uz",
        tr("Qoʻshimcha oqimlar", "Дополнительные потоки"),
        "https://raw.githubusercontent.com/shcherbynaapp-ctrl/uz_tv/HEAD/playlists/uz-extra.m3u",
    )

    /** Джерела, які завантажує додаток: вибрані користувачем плюс додаткові. */
    fun active(selected: Set<String>): List<Source> =
        all.filter { it.id in selected }.ifEmpty { defaults } + extra
}

object Categories {
    private val names = mapOf(
        "animation" to tr("Multfilmlar", "Мультфильмы"),
        "auto" to tr("Avto", "Авто"),
        "business" to tr("Biznes", "Бизнес"),
        "classic" to tr("Klassika", "Классика"),
        "comedy" to tr("Komediya", "Комедии"),
        "cooking" to tr("Pazandachilik", "Кулинария"),
        "culture" to tr("Madaniyat", "Культура"),
        "documentary" to tr("Hujjatli", "Документальные"),
        "education" to tr("Taʼlim", "Образование"),
        "entertainment" to tr("Koʻngilochar", "Развлекательные"),
        "family" to tr("Oilaviy", "Семейные"),
        "general" to tr("Umumiy", "Общие"),
        "kids" to tr("Bolalar", "Детские"),
        "legislative" to tr("Parlament", "Парламентские"),
        "lifestyle" to tr("Turmush tarzi", "Стиль жизни"),
        "movies" to tr("Kino", "Кино"),
        "music" to tr("Musiqa", "Музыка"),
        "news" to tr("Yangiliklar", "Новости"),
        "outdoor" to tr("Tabiat va dam olish", "Природа и отдых"),
        "relax" to tr("Relaks", "Релакс"),
        "religious" to tr("Diniy", "Религиозные"),
        "science" to tr("Fan", "Наука"),
        "series" to tr("Seriallar", "Сериалы"),
        "shop" to tr("Doʻkonlar", "Магазины"),
        "sports" to tr("Sport", "Спорт"),
        "travel" to tr("Sayohat", "Путешествия"),
        "weather" to tr("Ob-havo", "Погода"),
        "public" to tr("Davlat", "Государственные"),
        "interactive" to tr("Interaktiv", "Интерактивные"),
        "undefined" to tr("Boshqa", "Другое"),
    )

    /** Порядок рядів на головному екрані. */
    val homeOrder = listOf(
        "news", "general", "entertainment", "movies", "series", "sports", "kids",
        "animation", "music", "documentary", "science", "education", "culture",
        "lifestyle", "cooking", "travel", "religious", "business", "undefined",
    )

    fun title(id: String): String = names[id.lowercase()] ?: id.replaceFirstChar { it.uppercase() }

    fun normalize(raw: String): String = raw.trim().lowercase().ifEmpty { "undefined" }

    val hidden = setOf("xxx")
}
