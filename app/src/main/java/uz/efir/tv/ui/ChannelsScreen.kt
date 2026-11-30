package uz.efir.tv.ui

import uz.efir.tv.Lang

import uz.efir.tv.tr

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.efir.tv.EfirApp
import uz.efir.tv.data.ChannelUi
import uz.efir.tv.data.EpgState
import uz.efir.tv.data.M3uParser
import uz.efir.tv.data.StreamStatus

private enum class Segment(val title: String, val header: String) {
    PUBLIC(tr("Davlat", "Государственные"), tr("Davlat telekanallari", "Государственные телеканалы")),
    NATIONAL(tr("Xususiy", "Частные"), tr("Xususiy telekanallar", "Частные телеканалы")),
    OTHER(tr("Hududiy va boshqa", "Региональные и другие"), tr("Hududiy va boshqa kanallar", "Региональные и другие каналы")),
}

private fun segmentOf(item: ChannelUi): Segment = when {
    item.channel.isRegional -> Segment.OTHER
    item.channel.isPublic -> Segment.PUBLIC
    item.channel.isLocal -> Segment.NATIONAL
    else -> Segment.OTHER
}

@Composable
fun ChannelsScreen(
    actions: ChannelActions,
    modifier: Modifier = Modifier,
    focusSearch: Boolean = false,
    onSearchFocused: () -> Unit = {},
) {
    val repo = EfirApp.repo
    val visible by repo.visible.collectAsStateWithLifecycle()
    val epg by repo.epg.collectAsStateWithLifecycle()
    val favorites by repo.prefs.favorites.collectAsStateWithLifecycle()
    val scan by repo.scan.collectAsStateWithLifecycle()
    val now = rememberNow()

    var query by rememberSaveable { mutableStateOf("") }
    var segmentIndex by rememberSaveable { mutableIntStateOf(0) }
    // Показуємо лише розділи, де є канали.
    val segments = remember(visible) {
        Segment.entries.filter { s -> visible.any { segmentOf(it) == s } }.ifEmpty { listOf(Segment.NATIONAL) }
    }
    val segment = segments[segmentIndex.coerceIn(0, segments.lastIndex)]
    val focus = remember { FocusRequester() }
    LaunchedEffect(focusSearch) {
        if (focusSearch) {
            runCatching { focus.requestFocus() }
            onSearchFocused()
        }
    }

    val filtered = remember(visible, query, segment) {
        val q = query.trim()
        if (q.isNotEmpty()) {
            val nq = M3uParser.normalizeName(q)
            visible.filter {
                it.channel.name.contains(q, true) || it.channel.latinName.contains(q, true) ||
                    (nq.isNotEmpty() && M3uParser.normalizeName(it.channel.name).contains(nq))
            }
        } else {
            visible.filter { segmentOf(it) == segment }
        }
    }
    val ids = remember(filtered) { filtered.map { it.channel.id } }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Text(tr("Kanallar", "Каналы"), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(start = 20.dp, top = 16.dp, end = 20.dp))
        }
        item {
            SearchField(query, { query = it }, Modifier.padding(horizontal = 16.dp, vertical = 14.dp).focusRequester(focus))
        }
        if (query.isBlank()) {
            item {
                SegmentedControl(segments.map { it.title }, segments.indexOf(segment), { segmentIndex = it }, Modifier.padding(horizontal = 16.dp))
            }
        }
        item {
            SectionLabel(
                if (query.isBlank()) segment.header else tr("Qidiruv natijalari", "Результаты поиска"),
                Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 6.dp),
                trailing = if (Lang.ru) "${filtered.size} ${plural(filtered.size, "канал", "канала", "каналов")}" else "${filtered.size} ta kanal",
            )
        }
        if (scan.running) {
            item {
                Text(
                    tr("Kanallar tekshirilmoqda: ${scan.total} tadan ${scan.checked}", "Проверяем каналы: ${scan.checked} из ${scan.total}"),
                    style = MaterialTheme.typography.bodySmall,
                    color = EfirColors.Muted,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
        }
        if (filtered.isEmpty()) {
            item {
                EmptyState(
                    if (query.isNotBlank()) tr("Hech narsa topilmadi", "Ничего не найдено") else tr("Hozircha bu yerda kanal yoʻq", "Здесь пока нет каналов"),
                    if (scan.running) tr("Kuting, oqimlar tekshirilmoqda.", "Подождите, проверяем потоки.") else tr("Boshqa boʻlim yoki qidiruvni sinab koʻring.", "Попробуйте другой раздел или поиск."),
                )
            }
        }
        items(filtered, key = { it.channel.id }) { item ->
            Column(Modifier.animateItem()) {
                ChannelRow(
                    item, epg, now,
                    isFavorite = item.channel.id in favorites,
                    onClick = { actions.play(item.channel.id, ids) },
                    onFavorite = { repo.prefs.toggleFavorite(item.channel.id) },
                    onLongClick = { actions.menu(item.channel) },
                )
                HorizontalDivider(color = EfirColors.Stroke.copy(alpha = 0.6f), modifier = Modifier.padding(start = 20.dp))
            }
        }
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(EfirColors.Card).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, null, tint = EfirColors.Muted)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
            if (value.isEmpty()) Text(tr("Qidiruv: Sevimli, Yoshlar…", "Поиск: Sevimli, Yoshlar…"), color = EfirColors.Muted, fontSize = 16.sp)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = EfirColors.Text, fontSize = 16.sp),
                cursorBrush = SolidColor(EfirColors.Yellow),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            IconButton(onClick = { onChange("") }) { Icon(Icons.Filled.Clear, tr("Tozalash", "Очистить"), tint = EfirColors.Muted) }
        }
    }
}

@Composable
fun SegmentedControl(titles: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(EfirColors.Card).padding(5.dp)) {
        titles.forEachIndexed { i, t ->
            val on = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (on) EfirColors.Yellow else EfirColors.Card)
                    .focusRing(RoundedCornerShape(14.dp))
                    .clickable { onSelect(i) }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(t, color = if (on) EfirColors.OnYellow else EfirColors.Text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChannelRow(
    item: ChannelUi,
    epg: EpgState,
    now: Long,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onFavorite: () -> Unit,
    onLongClick: () -> Unit = onFavorite,
) {
    val (live, next) = nowAndNext(epg.programmes[item.channel.id], now)
    Row(
        Modifier
            .fillMaxWidth()
            .focusRing(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LogoTile(item.channel, size = 52.dp, corner = 14.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.channel.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (item.isNew) { Spacer(Modifier.width(8.dp)); NewBadge() }
                qualityBadge(item.channel)?.let { Spacer(Modifier.width(8.dp)); HdBadge(text = it) }
            }
            Spacer(Modifier.height(3.dp))
            when {
                item.status == StreamStatus.OFFLINE ->
                    Text(tr("Mavjud emas", "Недоступен"), style = MaterialTheme.typography.bodySmall, color = EfirColors.Live)
                live != null -> {
                    Text(
                        live.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = EfirColors.Text.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(7.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProgressLine(live.progress(now), Modifier.weight(1f))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (next != null) tr("keyin ${formatTime(next.start)}", "далее ${formatTime(next.start)}") else tr("${formatTime(live.stop)} gacha", "до ${formatTime(live.stop)}"),
                            style = MaterialTheme.typography.bodySmall,
                            color = EfirColors.Muted,
                        )
                    }
                }
                else -> Text(categoryText(item.channel), style = MaterialTheme.typography.bodySmall, color = EfirColors.Muted)
            }
        }
        IconButton(onClick = onFavorite) {
            Icon(
                if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = tr("Sevimlilar", "Избранное"),
                tint = if (isFavorite) EfirColors.Yellow else EfirColors.Faint,
            )
        }
    }
}
