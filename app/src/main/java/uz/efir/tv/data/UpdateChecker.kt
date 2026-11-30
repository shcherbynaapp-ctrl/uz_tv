package uz.efir.tv.data

import org.json.JSONObject
import uz.efir.tv.BuildConfig

data class UpdateInfo(val versionCode: Int, val versionName: String, val apkUrl: String, val notes: String)

/**
 * Перевіряє, чи є новіша версія додатка: останній реліз репозиторію uz_tv на GitHub.
 * Тег релізу "build-N", де N збігається з versionCode, а APK прикладено до релізу.
 */
object UpdateChecker {
    const val URL = "https://api.github.com/repos/shcherbynaapp-ctrl/uz_tv/releases/latest"

    fun check(): UpdateInfo? = try {
        val o = JSONObject(Http.getText(URL))
        val code = o.getString("tag_name").substringAfterLast('-').toInt()
        val assets = o.getJSONArray("assets")
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
            .first { it.getString("name").endsWith(".apk") }
            .getString("browser_download_url")
        val info = UpdateInfo(
            versionCode = code,
            versionName = "1.$code",
            apkUrl = apk,
            notes = o.optString("body").lineSequence().firstOrNull { it.isNotBlank() && !it.startsWith("#") }.orEmpty(),
        )
        if (info.versionCode > BuildConfig.VERSION_CODE) info else null
    } catch (e: Exception) {
        null
    }
}
