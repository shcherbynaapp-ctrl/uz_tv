package uz.efir.tv.ui

import uz.efir.tv.Lang

import uz.efir.tv.tr

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.efir.tv.EfirApp
import uz.efir.tv.data.Categories
import uz.efir.tv.data.ChannelUi
import uz.efir.tv.data.EpgState
import uz.efir.tv.data.LoadState
import uz.efir.tv.data.Programme
import uz.efir.tv.data.ScanState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.ui.graphics.Brush
import java.util.Calendar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Групи для фільтра на головній: id -> категорії iptv-org. */
private val homeFilters = listOf(
    tr("Yangiliklar", "Новости") to setOf("news", "business", "legislative"),
    tr("Kino va seriallar", "Кино и сериалы") to setOf("movies", "series", "classic", "comedy"),
    tr("Musiqa", "Музыка") to setOf("music"),
    tr("Bolalar uchun", "Детские") to setOf("kids", "animation", "family"),
    tr("Sport", "Спорт") to setOf("sports", "outdoor", "auto"),
    tr("Maʼrifiy", "Познавательные") to setOf("documentary", "science", "education", "travel", "culture"),
    tr("Koʻngilochar", "Развлечения") to setOf("entertainment", "lifestyle", "cooking", "relax"),
)

@Composable
fun HomeScreen(actions: ChannelActions, modifier: Modifier = Modifier, onSearch: () -> Unit, onGuide: () -> Unit) {
    val repo = EfirApp.repo
    val load by repo.load.collectAsStateWithLifecycle()
    val visible by repo.visible.collectAsStateWithLifecycle()
    val scan by repo.scan.collectAsStateWithLifecycle()
    val epg by repo.epg.collectAsStateWithLifecycle()
    val recents by repo.prefs.recents.collectAsStateWithLifecycle()
    val favorites by repo.prefs.favorites.collectAsStateWithLifecycle()
    val now = rememberNow()
    var filter by rememberSaveable { mutableStateOf<String?>(null) }

    val byId = remember(visible) { visible.associateBy { it.channel.id } }
    val allIds = remember(visible) { visible.map { it.channel.id } }
    // Передача, що йде зараз, для кожного каналу: рахуємо один раз, а не в кожній картці.
    val live = remember(epg, now) {
        val m = HashMap<String, Programme>()
        for ((id, list) in epg.programmes) list.firstOrNull { it.isLive(now) }?.let { m[id] = it }
        m
    }
    val recentItems = remember(byId, recents) { recents.mapNotNull { byId[it] } }
    val continueItem = recentItems.firstOrNull()
    val onAir = remember(visible, live, favorites) {
        visible.filter { it.channel.id in live }
            .sortedWith(compareBy<ChannelUi>({ it.channel.id !in favorites }, { !it.channel.isLocal }))
            .take(15)
    }
    val filters = remember(visible) {
        homeFilters.filter { (_, cats) -> visible.any { v -> v.channel.categories.any { it in cats } } }
    }
    val grid = remember(visible, filter) {
        val cats = homeFilters.firstOrNull { it.first == filter }?.second
        if (cats == null) visible else visible.filter { v -> v.channel.categories.any { it in cats } }
    }
    val gridIds = remember(grid) { grid.map { it.channel.id } }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(160.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        full("header") { Header(now, onSearch, onGuide) }
        if (scan.running) full("scan") { ScanBanner(scan, visible.size) }

        // Заглушки, поки йде перше завантаження.
        if (visible.isEmpty() && load !is LoadState.Error) {
            full("sk1") { Box(Modifier.fillMaxWidth().height(104.dp).shimmer(RoundedCornerShape(24.dp))) }
            full("sk2") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(2) { Box(Modifier.width(272.dp).height(156.dp).shimmer(RoundedCornerShape(22.dp))) }
                }
            }
            items(8, contentType = { "sk" }) { Box(Modifier.fillMaxWidth().height(128.dp).shimmer(RoundedCornerShape(20.dp))) }
        }

        val loadState = load
        if (loadState is LoadState.Error && visible.isEmpty()) {
            full("error") {
                EmptyState(tr("Aloqa yoʻq", "Нет соединения"), loadState.message) {
                    Button(onClick = { repo.start(forceNetwork = true) }) { Text(tr("Qayta urinish", "Попробовать ещё")) }
                }
            }
        }

        if (continueItem != null) {
            full("continue") {
                ContinueCard(continueItem, live[continueItem.channel.id], now) {
                    actions.play(continueItem.channel.id, recentItems.map { it.channel.id })
                }
            }
            if (recentItems.size > 1) {
                full("recents") {
                    val rest = recentItems.drop(1)
                    val ids = recentItems.map { it.channel.id }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(rest, key = { it.channel.id }) { item ->
                            LogoTile(
                                item.channel,
                                modifier = Modifier.clip(RoundedCornerShape(16.dp)).focusRing(RoundedCornerShape(16.dp))
                                    .clickable { actions.play(item.channel.id, ids) },
                                size = 56.dp,
                                corner = 16.dp,
                            )
                        }
                    }
                }
            }
        }

        if (onAir.isNotEmpty()) {
            full("onair_t") { SectionTitle(tr("Hozir efirda", "Сейчас в эфире"), tr("Dastur", "Программа"), onGuide) }
            full("onair") {
                val state = rememberLazyListState()
                val ids = onAir.map { it.channel.id }
                LazyRow(
                    state = state,
                    flingBehavior = rememberSnapFlingBehavior(state),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Без ключів: при оновленні списку карусель лишається на початку, а не зсувається.
                    items(onAir.size) { i ->
                        val item = onAir[i]
                        val p = live[item.channel.id] ?: return@items
                        OnAirCard(item, p, now, onClick = { actions.play(item.channel.id, ids) }, onLongClick = { actions.menu(item.channel) })
                    }
                }
            }
        }

        if (visible.isNotEmpty()) full("all_t") { SectionTitle(tr("Barcha kanallar", "Все каналы"), "${visible.size}") }

        if (filters.isNotEmpty()) {
            full("filters") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { FilterPill(tr("Barchasi", "Все"), filter == null) { filter = null } }
                    items(filters, key = { it.first }) { (title, _) ->
                        FilterPill(title, filter == title) { filter = if (filter == title) null else title }
                    }
                }
            }
        }

        if (grid.isEmpty() && scan.running) {
            full("searching") { EmptyState(tr("Ishlaydigan kanallarni qidiryapmiz", "Ищем рабочие каналы"), tr("Ular tekshiruvdan soʻng darhol shu yerda paydo boʻladi.", "Они будут появляться здесь сразу после проверки.")) }
        }

        items(grid, key = { it.channel.id }, contentType = { "channel" }) { item ->
            ChannelCard(
                item, live[item.channel.id], now,
                onClick = { actions.play(item.channel.id, gridIds) },
                onLongClick = { actions.menu(item.channel) },
                modifier = Modifier.animateItem(),
            )
        }
    }
}

private fun LazyGridScope.full(key: String, content: @Composable () -> Unit) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = key) { content() }
}

private val dateFormat = SimpleDateFormat("EEEE, d MMMM", Lang.locale)

private fun greeting(now: Long): String {
    val h = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY)
    return when (h) {
        in 5..11 -> tr("Xayrli tong", "Доброе утро")
        in 12..17 -> tr("Xayrli kun", "Добрый день")
        in 18..22 -> tr("Xayrli kech", "Добрый вечер")
        else -> tr("Xayrli tun", "Доброй ночи")
    }
}

@Composable
private fun Header(now: Long, onSearch: () -> Unit, onGuide: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrandMark(34)
            Spacer(Modifier.width(10.dp))
            Text(tr("Efir UZ", "Efir UZ"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            RoundIcon(Icons.Outlined.CalendarMonth, tr("Teledastur", "Телепрограмма"), onGuide)
            Spacer(Modifier.width(8.dp))
            RoundIcon(Icons.Filled.Search, tr("Qidiruv", "Поиск"), onSearch)
        }
        Spacer(Modifier.height(18.dp))
        Text(greeting(now), style = MaterialTheme.typography.headlineMedium)
        Text(
            dateFormat.format(Date(now)).replaceFirstChar { it.uppercase() },
            style = MaterialTheme.typography.bodyMedium,
            color = EfirColors.Muted,
        )
    }
}

@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(44.dp).focusRing(CircleShape),
        colors = IconButtonDefaults.iconButtonColors(containerColor = EfirColors.Card),
    ) { Icon(icon, label, tint = EfirColors.Text, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun SectionTitle(text: String, trailing: String? = null, onTrailing: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (trailing != null) {
            Text(
                trailing,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (onTrailing != null) EfirColors.Yellow else EfirColors.Muted,
                modifier = if (onTrailing != null) Modifier.clip(CircleShape).clickable(onClick = onTrailing).padding(horizontal = 8.dp, vertical = 4.dp) else Modifier,
            )
        }
    }
}

/** Знак додатка: синьо-жовтий квадрат. */
@Composable
fun BrandMark(size: Int = 40) {
    Column(Modifier.size(size.dp).clip(RoundedCornerShape((size / 3.5).dp))) {
        // Кольори прапора Узбекистану.
        Box(Modifier.fillMaxWidth().weight(1f).background(androidx.compose.ui.graphics.Color(0xFF0099B5)))
        Box(Modifier.fillMaxWidth().weight(1f).background(androidx.compose.ui.graphics.Color(0xFF1EB53A)))
    }
}

@Composable
private fun ScanBanner(scan: ScanState, count: Int) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(EfirColors.Card).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.CircularProgressIndicator(
            progress = { scan.progress },
            modifier = Modifier.size(22.dp),
            color = EfirColors.Yellow,
            trackColor = EfirColors.Stroke,
            strokeWidth = 3.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(tr("Kanallar tekshirilmoqda", "Проверяем каналы"), style = MaterialTheme.typography.titleSmall)
            Text(tr("${scan.total} tadan ${scan.checked} · ishlaydi: $count", "${scan.checked} из ${scan.total} · работает $count"), style = MaterialTheme.typography.bodySmall, color = EfirColors.Muted)
        }
    }
}

private fun minutesLeft(p: Programme, now: Long): String {
    val m = ((p.stop - now) / 60_000).toInt().coerceAtLeast(1)
    return if (Lang.ru) (if (m >= 60) "ещё ${m / 60} ч ${m % 60} мин" else "ещё $m мин")
    else (if (m >= 60) "yana ${m / 60} soat ${m % 60} daq" else "yana $m daq")
}

@Composable
private fun ContinueCard(item: ChannelUi, live: Programme?, now: Long, onPlay: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(EfirColors.hero)
            .border(1.dp, Color(0x12FFFFFF), shape)
            .focusRing(shape)
            .clickable(onClick = onPlay)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LogoTile(item.channel, size = 64.dp, corner = 18.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(tr("KOʻRISHNI DAVOM ETTIRISH", "ПРОДОЛЖИТЬ ПРОСМОТР"), style = MaterialTheme.typography.labelSmall, color = EfirColors.Yellow)
            Spacer(Modifier.height(4.dp))
            Text(item.channel.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                live?.title ?: categoryText(item.channel),
                style = MaterialTheme.typography.bodySmall,
                color = EfirColors.Text.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (live != null) {
                Spacer(Modifier.height(8.dp))
                ProgressLine(live.progress(now))
            }
        }
        Spacer(Modifier.width(14.dp))
        Box(Modifier.size(48.dp).clip(CircleShape).background(EfirColors.Yellow), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.PlayArrow, tr("Koʻrish", "Смотреть"), tint = EfirColors.OnYellow, modifier = Modifier.size(28.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OnAirCard(item: ChannelUi, p: Programme, now: Long, onClick: () -> Unit, onLongClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    val tint = EfirColors.tint(item.channel.name)
    Column(
        Modifier
            .width(272.dp)
            .height(160.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.32f), EfirColors.Card, EfirColors.Card)))
            .border(1.dp, Color(0x10FFFFFF), shape)
            .focusRing(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LogoTile(item.channel, size = 36.dp, corner = 10.dp)
            Spacer(Modifier.width(10.dp))
            Text(
                item.channel.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = EfirColors.Text.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(Modifier.size(8.dp).clip(CircleShape).background(EfirColors.Live))
        }
        Spacer(Modifier.weight(1f))
        Text(
            p.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${formatTime(p.start)} – ${formatTime(p.stop)}",
                style = MaterialTheme.typography.bodySmall,
                color = EfirColors.Muted,
                modifier = Modifier.weight(1f),
            )
            Text(minutesLeft(p, now), style = MaterialTheme.typography.bodySmall, color = EfirColors.Yellow, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        ProgressLine(p.progress(now))
    }
}

@Composable
fun FilterPill(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        Modifier
            .clip(CircleShape)
            .focusRing(CircleShape)
            .background(if (selected) EfirColors.Yellow else EfirColors.Card)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        color = if (selected) EfirColors.OnYellow else EfirColors.Text.copy(alpha = 0.85f),
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
    )
}

/** Картка каналу для сіток (улюблені тощо). */
@Composable
fun GridCard(item: ChannelUi, epg: EpgState, now: Long, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    val (live, _) = nowAndNext(epg.programmes[item.channel.id], now)
    ChannelCard(item, live, now, onClick, onLongClick, modifier)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChannelCard(item: ChannelUi, live: Programme?, now: Long, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp)
    val tint = EfirColors.tint(item.channel.name)
    Column(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.14f), EfirColors.Card), endY = 220f))
            .focusRing(shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            LogoTile(item.channel, size = 52.dp, corner = 14.dp)
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                if (item.isNew) NewBadge()
                else qualityBadge(item.channel)?.let { HdBadge(text = it) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            item.channel.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            live?.title ?: categoryText(item.channel),
            style = MaterialTheme.typography.bodySmall,
            color = EfirColors.Muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(10.dp))
        if (live != null) ProgressLine(live.progress(now)) else Spacer(Modifier.height(3.dp))
    }
}
