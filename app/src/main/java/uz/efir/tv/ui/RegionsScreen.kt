package uz.efir.tv.ui

import uz.efir.tv.Lang

import uz.efir.tv.tr

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.efir.tv.EfirApp
import uz.efir.tv.data.Regions

private fun localText(n: Int) =
    if (n == 0) tr("respublika kanallari", "общенациональные") else if (Lang.ru) "$n ${plural(n, "местный канал", "местных канала", "местных каналов")}" else "$n ta mahalliy kanal"

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RegionsScreen(modifier: Modifier = Modifier, openRegion: (String) -> Unit) {
    val repo = EfirApp.repo
    val visible by repo.visible.collectAsStateWithLifecycle()
    val settings by repo.prefs.settings.collectAsStateWithLifecycle()
    val counts = remember(visible) {
        Regions.all.associate { r -> r.code to visible.count { r.code in it.channel.regions } }
    }
    val mine = Regions.byCode(settings.myRegion)

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(top = 16.dp, start = 4.dp)) {
                Text(tr("Hududlar", "Регионы"), style = MaterialTheme.typography.headlineMedium)
                Text(tr("Viloyatingizdagi mahalliy kanallar", "Местные каналы вашего региона"), color = EfirColors.Muted, modifier = Modifier.padding(top = 4.dp))
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(EfirColors.Yellow.copy(alpha = 0.08f))
                    .border(1.5.dp, EfirColors.Yellow, RoundedCornerShape(24.dp))
                    .clickable(enabled = mine != null) { mine?.let { openRegion(it.code) } }
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Place, null, tint = EfirColors.Yellow, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("MENING HUDUDIM", "МОЙ РЕГИОН"), style = MaterialTheme.typography.labelSmall, color = EfirColors.Yellow)
                    Text(
                        mine?.name ?: tr("Hududingizni tanlang", "Выберите свой регион"),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                    Text(
                        if (mine != null) localText(counts[mine.code] ?: 0) else tr("Quyidagi hudud nomini bosib turing", "Удерживайте название региона ниже"),
                        color = EfirColors.Muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (mine != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = EfirColors.Yellow)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            SectionLabel(tr("Barcha hududlar", "Все регионы"), Modifier.padding(top = 14.dp, start = 4.dp))
        }
        items(Regions.all, key = { it.code }) { r ->
            val n = counts[r.code] ?: 0
            Column(
                Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(EfirColors.Card)
                    .focusRing(RoundedCornerShape(18.dp))
                    .combinedClickable(
                        onClick = { openRegion(r.code) },
                        onLongClick = { repo.prefs.updateSettings { it.copy(myRegion = r.code) } },
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Text(r.name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Spacer(Modifier.height(4.dp))
                Text(
                    localText(n),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (n > 0) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (n > 0) EfirColors.Yellow else EfirColors.Muted,
                )
            }
        }
    }
}

@Composable
fun RegionScreen(code: String, actions: ChannelActions, modifier: Modifier = Modifier, onBack: () -> Unit) {
    val repo = EfirApp.repo
    val visible by repo.visible.collectAsStateWithLifecycle()
    val epg by repo.epg.collectAsStateWithLifecycle()
    val favorites by repo.prefs.favorites.collectAsStateWithLifecycle()
    val settings by repo.prefs.settings.collectAsStateWithLifecycle()
    val now = rememberNow()
    val region = Regions.byCode(code) ?: return
    val local = remember(visible, code) { visible.filter { code in it.channel.regions } }
    val national = remember(visible) { visible.filter { it.channel.isLocal && !it.channel.isRegional }.take(12) }
    val ids = remember(local, national) { (local + national).map { it.channel.id } }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.padding(start = 4.dp, top = 8.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Orqaga", "Назад")) }
                Text(region.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            }
        }
        if (settings.myRegion != code) {
            item {
                Button(
                    onClick = { repo.prefs.updateSettings { it.copy(myRegion = code) } },
                    colors = ButtonDefaults.buttonColors(containerColor = EfirColors.Card, contentColor = EfirColors.Yellow),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                ) { Text(tr("Mening hududim qilish", "Сделать моим регионом")) }
            }
        }
        item {
            SectionLabel(tr("Mahalliy kanallar", "Местные каналы"), Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp), trailing = "${local.size}")
        }
        if (local.isEmpty()) {
            item {
                Text(
                    tr("Bu hudud uchun hozircha alohida ishlaydigan kanal yoʻq. Quyida respublika kanallari.", "Для этого региона пока нет отдельных рабочих каналов. Ниже общенациональные."),
                    color = EfirColors.Muted,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }
        items(local, key = { "l_" + it.channel.id }) { item ->
            ChannelRow(item, epg, now, item.channel.id in favorites, { actions.play(item.channel.id, ids) }, { repo.prefs.toggleFavorite(item.channel.id) }, { actions.menu(item.channel) })
            HorizontalDivider(color = EfirColors.Stroke.copy(alpha = 0.6f), modifier = Modifier.padding(start = 20.dp))
        }
        item {
            SectionLabel(tr("Respublika kanallari", "Общенациональные"), Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 6.dp))
        }
        items(national, key = { "n_" + it.channel.id }) { item ->
            ChannelRow(item, epg, now, item.channel.id in favorites, { actions.play(item.channel.id, ids) }, { repo.prefs.toggleFavorite(item.channel.id) }, { actions.menu(item.channel) })
            HorizontalDivider(color = EfirColors.Stroke.copy(alpha = 0.6f), modifier = Modifier.padding(start = 20.dp))
        }
    }
}
