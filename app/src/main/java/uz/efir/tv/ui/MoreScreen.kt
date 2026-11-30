package uz.efir.tv.ui

import uz.efir.tv.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.efir.tv.EfirApp
import kotlinx.coroutines.launch
import uz.efir.tv.data.Sources

@Composable
fun MoreScreen(modifier: Modifier = Modifier, onGuide: () -> Unit = {}) {
    val repo = EfirApp.repo
    val settings by repo.prefs.settings.collectAsStateWithLifecycle()
    val scan by repo.scan.collectAsStateWithLifecycle()
    val epg by repo.epg.collectAsStateWithLifecycle()
    var sourcesChanged by remember { mutableStateOf(false) }
    val hiddenIds by repo.prefs.hidden.collectAsStateWithLifecycle()
    var showHidden by remember { mutableStateOf(false) }
    var updateState by remember { mutableStateOf<String?>(null) }
    var update by remember { mutableStateOf<uz.efir.tv.data.UpdateInfo?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Row(Modifier.padding(start = 20.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BrandMark(36)
            Spacer(Modifier.width(12.dp))
            Text(tr("Yana", "Ещё"), style = MaterialTheme.typography.headlineMedium)
        }

        Group("Til · Язык") {
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val activity = context as? android.app.Activity
                FilterPill("Oʻzbekcha", !uz.efir.tv.Lang.ru) { activity?.let { uz.efir.tv.Lang.switch(it, false) } }
                FilterPill("Русский", uz.efir.tv.Lang.ru) { activity?.let { uz.efir.tv.Lang.switch(it, true) } }
            }
        }

        Group(tr("Kanallar", "Каналы")) {
            SwitchRow(tr("Faqat ishlaydigan kanallar", "Только рабочие каналы"), tr("Javob bermayotgan kanallar yashiriladi", "Неотвечающие каналы скрываются"), settings.onlyWorking) { v ->
                repo.prefs.updateSettings { it.copy(onlyWorking = v) }
            }
            Divider()
            SwitchRow(tr("Geo-cheklanganlarni yashirish", "Скрыть гео-ограниченные"), tr("Oʻzbekistonda ishlamasligi mumkin", "Могут не работать в Узбекистане"), settings.hideGeoBlocked) { v ->
                repo.prefs.updateSettings { it.copy(hideGeoBlocked = v) }
            }
            Divider()
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Kanallarni tekshirish", "Проверка каналов"))
                    Text(
                        when {
                            scan.running -> tr("${scan.total} tadan ${scan.checked} tasi tekshirildi", "Проверено ${scan.checked} из ${scan.total}")
                            scan.lastScan > 0 -> tr("Oxirgisi ${formatTime(scan.lastScan)} da, ishlaydi: ${scan.online}", "Последняя в ${formatTime(scan.lastScan)}, работает ${scan.online}")
                            else -> tr("Hali tekshirilmagan", "Ещё не проверялись")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = EfirColors.Muted,
                    )
                }
                Button(
                    onClick = { repo.rescan() },
                    enabled = !scan.running,
                    colors = ButtonDefaults.buttonColors(containerColor = EfirColors.Yellow, contentColor = EfirColors.OnYellow),
                ) { Text(tr("Tekshirish", "Проверить")) }
            }
        }

        Group(tr("Koʻrish", "Просмотр")) {
            SwitchRow(tr("Toʻliq ekranda ochish", "Открывать на весь экран"), tr("Pleyer darhol albom holatida", "Плеер сразу в альбомной ориентации"), settings.fullscreenOnOpen) { v ->
                repo.prefs.updateSettings { it.copy(fullscreenOnOpen = v) }
            }
            Divider()
            SwitchRow(tr("Oxirgi kanalni yoqish", "Включать последний канал"), tr("Ishga tushgach, oxirgi koʻrilgan kanalni ochish", "После запуска сразу открывать то, что смотрели"), settings.autoplayLast) { v ->
                repo.prefs.updateSettings { it.copy(autoplayLast = v) }
            }
            Divider()
            SwitchRow(tr("Kanallarni fonda tekshirish", "Проверять каналы в фоне"), tr("Roʻyxat yangi boʻlishi uchun har 4 soatda Wi-Fi orqali", "Каждые 4 часа через Wi-Fi, чтобы список был свежим"), settings.backgroundCheck) { v ->
                repo.prefs.updateSettings { it.copy(backgroundCheck = v) }
                uz.efir.tv.work.ScanWorker.schedule(context, v)
            }
            Divider()
            Row(Modifier.fillMaxWidth().focusRing(RoundedCornerShape(20.dp)).clickable { showHidden = !showHidden }.padding(16.dp)) {
                Column {
                    Text(tr("Yashirilgan kanallar", "Скрытые каналы"))
                    Text(
                        if (hiddenIds.isEmpty()) tr("Yoʻq. Kanal menyusidan yashirish mumkin (kanalni bosib turing)", "Нет. Скрыть можно в меню канала (удерживайте его)") else tr("${hiddenIds.size}: qaytarish uchun bosing", "${hiddenIds.size}: нажмите, чтобы вернуть"),
                        style = MaterialTheme.typography.bodySmall,
                        color = EfirColors.Muted,
                    )
                }
            }
            if (showHidden) {
                for (id in hiddenIds) {
                    val ch = repo.channel(id)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (ch != null) LogoTile(ch, size = 40.dp, corner = 10.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(ch?.name ?: id, Modifier.weight(1f))
                        androidx.compose.material3.TextButton(onClick = { repo.prefs.setHidden(id, false) }) {
                            Text(tr("Qaytarish", "Вернуть"), color = EfirColors.Yellow)
                        }
                    }
                }
            }
        }

        Group(tr("Teledastur", "Телепрограмма")) {
            Row(Modifier.fillMaxWidth().focusRing(RoundedCornerShape(20.dp)).clickable { onGuide() }.padding(16.dp)) {
                Column {
                    Text(tr("Dastur jadvalini ochish", "Открыть сетку программы"))
                    Text(tr("Barcha kanallar vaqt boʻyicha, koʻrsatuv eslatmalari", "Все каналы по времени, напоминания о передачах"), style = MaterialTheme.typography.bodySmall, color = EfirColors.Muted)
                }
            }
            Divider()
            SwitchRow(tr("Dasturni koʻrsatish", "Показывать программу"), tr("Mavjud boʻlsa, koʻrsatuvlar jadvali", "Расписание передач, где оно есть"), settings.epgEnabled) { v ->
                repo.prefs.updateSettings { it.copy(epgEnabled = v) }
                if (v) repo.loadEpg(force = true)
            }
            Divider()
            Row(Modifier.fillMaxWidth().clickable { repo.loadEpg(force = true) }.padding(16.dp)) {
                Column {
                    Text(tr("Dasturni yangilash", "Обновить программу"))
                    Text(
                        when {
                            epg.loading -> tr("Yuklanmoqda…", "Загрузка…")
                            epg.programmes.isNotEmpty() -> tr("${epg.programmes.size} ta kanal uchun jadval bor", "Есть расписание для ${epg.programmes.size} каналов")
                            epg.error != null -> epg.error!!
                            else -> tr("Jadval hali yuklanmagan", "Расписание ещё не загружено")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = EfirColors.Muted,
                    )
                }
            }
        }

        Group(tr("Boshqa davlatlar", "Другие страны")) {
            for ((i, src) in Sources.all.withIndex()) {
                if (i > 0) Divider()
                val checked = src.id in settings.sourceIds
                Row(
                    Modifier.fillMaxWidth().clickable {
                        repo.prefs.updateSettings { s ->
                            val ids = if (checked) s.sourceIds - src.id else s.sourceIds + src.id
                            s.copy(sourceIds = ids.ifEmpty { Sources.defaults.map { it.id }.toSet() })
                        }
                        sourcesChanged = true
                    }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = null,
                        modifier = Modifier.padding(12.dp),
                        colors = CheckboxDefaults.colors(checkedColor = EfirColors.Yellow, checkmarkColor = EfirColors.OnYellow),
                    )
                    Text(src.title)
                }
            }
            if (sourcesChanged) {
                Button(
                    onClick = { sourcesChanged = false; repo.start(forceNetwork = true) },
                    modifier = Modifier.padding(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EfirColors.Yellow, contentColor = EfirColors.OnYellow),
                ) { Text(tr("Qoʻllash", "Применить")) }
            }
        }

        Group(tr("Boshqa", "Другое")) {
            Row(Modifier.fillMaxWidth().focusRing(RoundedCornerShape(20.dp)).clickable { repo.prefs.clearRecents() }.padding(16.dp)) {
                Text(tr("Koʻrish tarixini tozalash", "Очистить историю просмотров"))
            }
            Divider()
            Row(
                Modifier.fillMaxWidth().focusRing(RoundedCornerShape(20.dp)).clickable {
                    val u = update
                    if (u != null) {
                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(u.apkUrl)))
                        return@clickable
                    }
                    updateState = tr("Tekshirilmoqda…", "Проверяем…")
                    scope.launch {
                        val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { uz.efir.tv.data.UpdateChecker.check() }
                        update = found
                        updateState = if (found != null) tr("${found.versionName} versiyasi mavjud. Yuklab olish uchun bosing", "Доступна версия ${found.versionName}. Нажмите, чтобы скачать") else tr("Sizda eng soʻnggi versiya", "У вас самая новая версия")
                    }
                }.padding(16.dp),
            ) {
                Column {
                    Text(tr("Versiya ${uz.efir.tv.BuildConfig.VERSION_NAME}", "Версия ${uz.efir.tv.BuildConfig.VERSION_NAME}"))
                    Text(updateState ?: tr("Yangilanishni tekshirish uchun bosing", "Нажмите, чтобы проверить обновления"), style = MaterialTheme.typography.bodySmall, color = EfirColors.Muted)
                }
            }
        }

        Text(
            tr("Efir UZ ochiq iptv-org katalogidagi ommaviy oqimlarni koʻrsatadi. Ilova video saqlamaydi va kanallar mazmuni uchun javob bermaydi. Translyatsiya huquqlari ularning egalariga tegishli.", "Efir UZ показывает публичные потоки из открытого каталога iptv-org. Приложение не хранит видео и не отвечает за содержимое каналов. Права на трансляции принадлежат их владельцам."),
            Modifier.padding(20.dp),
            style = MaterialTheme.typography.bodySmall,
            color = EfirColors.Muted,
        )
    }
}

@Composable
private fun Divider() = HorizontalDivider(color = EfirColors.Stroke, modifier = Modifier.padding(start = 16.dp))

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    SectionLabel(title, Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp))
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(20.dp)).background(EfirColors.Card)) {
        content()
    }
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().focusRing(RoundedCornerShape(20.dp)).clickable { onChange(!checked) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = EfirColors.Muted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = EfirColors.Yellow, checkedThumbColor = EfirColors.OnYellow),
        )
    }
}
