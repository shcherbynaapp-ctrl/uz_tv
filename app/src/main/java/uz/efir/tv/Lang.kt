package uz.efir.tv

import android.app.Activity
import android.content.Context
import android.content.Intent
import java.util.Locale

/**
 * Мова інтерфейсу: узбецька (латиниця) за замовчуванням або російська.
 * Мова читається один раз під час запуску процесу, тож після перемикання додаток перезапускається.
 */
object Lang {
    @Volatile
    var ru: Boolean = false
        private set

    private const val PREFS = "efir"
    private const val KEY = "lang"

    fun init(context: Context) {
        // Мова, вибрана в системних налаштуваннях «Мова додатка» (Android 13+), має перевагу.
        systemAppLanguage(context)?.let { ru = it == "ru"; return }
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        ru = when (saved) {
            "ru" -> true
            "uz" -> false
            // Перший запуск: якщо система російською, починаємо з російської.
            else -> Locale.getDefault().language == "ru"
        }
    }

    val locale: Locale get() = if (ru) Locale.forLanguageTag("ru") else Locale.forLanguageTag("uz-Latn")

    private fun systemAppLanguage(context: Context): String? {
        if (android.os.Build.VERSION.SDK_INT < 33) return null
        val locales = context.getSystemService(android.app.LocaleManager::class.java)?.applicationLocales ?: return null
        return if (locales.isEmpty) null else locales[0].language
    }

    /** Перемикає мову і перезапускає додаток. */
    fun switch(activity: Activity, toRu: Boolean) {
        if (toRu == ru) return
        val tag = if (toRu) "ru" else "uz"
        activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, tag).commit()
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            runCatching {
                activity.getSystemService(android.app.LocaleManager::class.java)?.applicationLocales =
                    android.os.LocaleList.forLanguageTags(tag)
            }
        }
        val intent = activity.packageManager.getLaunchIntentForPackage(activity.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        activity.startActivity(intent)
        activity.finishAffinity()
        Runtime.getRuntime().exit(0)
    }
}

/** Рядок інтерфейсу узбецькою або російською. */
fun tr(uz: String, ru: String): String = if (Lang.ru) ru else uz
