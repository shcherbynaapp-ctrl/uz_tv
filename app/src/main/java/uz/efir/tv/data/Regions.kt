package uz.efir.tv.data

import uz.efir.tv.tr

/** Hududlar Oʻzbekistonu (коди ISO 3166-2:UZ, як у iptv-org: "s/UZ-SA"). */
data class Region(val code: String, private val uz: String, private val ru: String, val keywords: List<String>) {
    val name: String get() = tr(uz, ru)
}

object Regions {
    val all = listOf(
        Region("UZ-TK", "Toshkent shahri", "Ташкент", listOf("toshkent", "tashkent", "тошкент", "ташкент")),
        Region("UZ-TO", "Toshkent viloyati", "Ташкентская область", listOf("nurafshon", "angren", "chirchiq", "toshkent viloyat")),
        Region("UZ-AN", "Andijon viloyati", "Андижанская область", listOf("andijon", "andijan", "андижан")),
        Region("UZ-BU", "Buxoro viloyati", "Бухарская область", listOf("buxoro", "bukhara", "бухар")),
        Region("UZ-FA", "Fargʻona viloyati", "Ферганская область", listOf("fargona", "farg'ona", "fargʻona", "fergana", "ферган", "vodiy")),
        Region("UZ-JI", "Jizzax viloyati", "Джизакская область", listOf("jizzax", "jizzakh", "джизак")),
        Region("UZ-NG", "Namangan viloyati", "Наманганская область", listOf("namangan", "наманган")),
        Region("UZ-NW", "Navoiy viloyati", "Навоийская область", listOf("navoiy", "navoi", "навои")),
        Region("UZ-QA", "Qashqadaryo viloyati", "Кашкадарьинская область", listOf("qashqadaryo", "kashkadarya", "кашкадар", "nasaf", "qarshi")),
        Region("UZ-SA", "Samarqand viloyati", "Самаркандская область", listOf("samarqand", "samarkand", "самарканд")),
        Region("UZ-SI", "Sirdaryo viloyati", "Сырдарьинская область", listOf("sirdaryo", "syrdarya", "сырдар", "guliston")),
        Region("UZ-SU", "Surxondaryo viloyati", "Сурхандарьинская область", listOf("surxondaryo", "surkhandarya", "сурхандар", "termiz")),
        Region("UZ-XO", "Xorazm viloyati", "Хорезмская область", listOf("xorazm", "khorezm", "хорезм", "urganch", "ellikqala")),
        Region("UZ-QR", "Qoraqalpogʻiston", "Каракалпакстан", listOf("qaraqalpaq", "qoraqalpog", "karakalpak", "каракалпак", "jaslar", "amudaryo")),
    )

    fun byCode(code: String?): Region? = all.firstOrNull { it.code == code }

    /** Запасний варіант, якщо в каталозі немає даних про регіон: шукаємо назву міста в назві каналу. */
    fun guess(name: String): Set<String> {
        val n = name.lowercase()
        // Загальнонаціональний «Toshkent» (НТРК) не вважаємо місцевим каналом столиці.
        if (n.trim() == "toshkent") return emptySet()
        return all.filter { r -> r.keywords.any { n.contains(it) } }.map { it.code }.toSet()
    }
}
