package uz.efir.tv.ui

import uz.efir.tv.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import uz.efir.tv.EfirApp
import uz.efir.tv.data.Channel
import uz.efir.tv.data.Programme

private const val DP_PER_MIN = 4.5f
private const val HALF_HOUR = 30 * 60 * 1000L
private val ROW_H = 76.dp
private val CH_W = 84.dp

/** Сітка телепрограми: канали рядками, час колонками. */
@Composable
fun GuideScreen(actions: ChannelActions, modifier: Modifier = Modifier, onBack: () -> Unit) {
    val repo = EfirApp.repo
    val visible by repo.visible.collectAsStateWithLifecycle()
    val epg by repo.epg.collectAsStateWithLifecycle()
    val reminders by repo.prefs.reminders.collectAsStateWithLifecycle()
    val now = rememberNow()
    var selected by remember { mutableStateOf<Pair<Channel, Programme>?>(null) }

    // Лише канали, для яких є програма на найближчі години: без порожніх рядків.
    val rows = remember(visible, epg, now / HALF_HOUR) {
        val until = now + 3 * 60 * 60 * 1000L
        visible.filter { v -> epg.programmes[v.channel.id]?.any { it.stop > now && it.start < until } == true }
    }
    val ids = remember(rows) { rows.map { it.channel.id } }
    val start = remember(now / HALF_HOUR) { (now - 60 * 60 * 1000L) / HALF_HOUR * HALF_HOUR }
    val end = remember(epg, start) {
        val last = epg.programmes.values.flatten().maxOfOrNull { it.stop } ?: (start + 24 * 3600_000L)
        minOf(last, start + 36 * 3600_000L)
    }
    val totalMin = ((end - start) / 60_000).toInt().coerceAtLeast(60)
    val totalWidth = (totalMin * DP_PER_MIN).dp
    val hs = rememberScrollState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    fun xOf(t: Long) = (((t - start) / 60_000f) * DP_PER_MIN).dp
    val scrollToNow: () -> Unit = {
        scope.launch { hs.animateScrollTo(with(density) { (xOf(now) - 60.dp).toPx().toInt().coerceAtLeast(0) }) }
    }
    LaunchedEffect(rows.isNotEmpty()) { if (rows.isNotEmpty()) scrollToNow() }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.focusRing(RoundedCornerShape(50))) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Orqaga", "Назад")) }
            Text(tr("Teledastur", "Телепрограмма"), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            FilterPill(tr("Hozir", "Сейчас"), true) { scrollToNow() }
        }
        if (rows.isEmpty()) {
            EmptyState(
                if (epg.loading) tr("Dastur yuklanmoqda…", "Загружаем программу…") else tr("Dastur mavjud emas", "Программа недоступна"),
                epg.error ?: tr("Jadval yuklangach shu yerda paydo boʻladi.", "Расписание появится, как только загрузится."),
            )
            return@Column
        }
        // Шкала часу.
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Spacer(Modifier.width(CH_W))
            Box(Modifier.weight(1f).horizontalScroll(hs)) {
                Box(Modifier.width(totalWidth).height(28.dp)) {
                    var t = start
                    while (t < end) {
                        Text(
                            dayLabel(t, now).removeSuffix(", ").let { if (it.isEmpty()) formatTime(t) else "$it ${formatTime(t)}" },
                            Modifier.offset(x = xOf(t) + 6.dp),
                            color = EfirColors.Muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        t += HALF_HOUR
                    }
                    Box(Modifier.offset(x = xOf(now)).width(2.dp).fillMaxHeight().background(EfirColors.Yellow))
                }
            }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            items(rows, key = { it.channel.id }) { item ->
                val list = epg.programmes[item.channel.id].orEmpty().filter { it.stop > start && it.start < end }
                Row(Modifier.fillMaxWidth().height(ROW_H).padding(vertical = 3.dp)) {
                    Box(
                        Modifier
                            .width(CH_W)
                            .fillMaxHeight()
                            .padding(horizontal = 8.dp)
                            .focusRing(RoundedCornerShape(16.dp))
                            .clickable { actions.play(item.channel.id, ids) },
                        contentAlignment = Alignment.Center,
                    ) { LogoTile(item.channel, size = 60.dp, corner = 16.dp) }
                    Box(Modifier.weight(1f).fillMaxHeight().horizontalScroll(hs)) {
                        Box(Modifier.width(totalWidth).fillMaxHeight()) {
                            for (p in list) {
                                val x = xOf(maxOf(p.start, start))
                                val w = xOf(minOf(p.stop, end)) - x
                                val live = p.isLive(now)
                                val reminded = "${item.channel.id}|${p.start}" in reminders
                                Box(
                                    Modifier
                                        .offset(x = x)
                                        .width((w - 3.dp).coerceAtLeast(8.dp))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (live) EfirColors.CardHigh else EfirColors.Card)
                                        .then(if (live) Modifier.border(1.dp, EfirColors.Yellow.copy(alpha = 0.6f), RoundedCornerShape(12.dp)) else Modifier)
                                        .focusRing(RoundedCornerShape(12.dp))
                                        .clickable { selected = item.channel to p }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                ) {
                                    // Назва «прилипає» до лівого краю екрана, якщо передача почалась раніше.
                                    val xPx = with(density) { x.toPx() }
                                    val maxShift = with(density) { (w - 90.dp).toPx() }.coerceAtLeast(0f)
                                    Column(Modifier.offset { IntOffset((hs.value - xPx).coerceIn(0f, maxShift).toInt(), 0) }) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                formatTime(p.start),
                                                fontSize = 12.sp,
                                                color = if (live) EfirColors.Yellow else EfirColors.Muted,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            if (reminded) {
                                                Spacer(Modifier.width(4.dp))
                                                Icon(Icons.Filled.NotificationsActive, null, tint = EfirColors.Yellow, modifier = Modifier.width(14.dp))
                                            }
                                        }
                                        Text(
                                            p.title,
                                            fontSize = 14.sp,
                                            fontWeight = if (live) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (live) {
                                        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(p.progress(now)).height(2.dp).background(EfirColors.Yellow))
                                    }
                                }
                            }
                            Box(Modifier.offset(x = xOf(now)).width(2.dp).fillMaxHeight().background(EfirColors.Yellow.copy(alpha = 0.7f)))
                        }
                    }
                }
            }
        }
    }

    selected?.let { (ch, p) ->
        ProgrammeSheet(ch, p, onWatch = { actions.play(ch.id, ids) }, onDismiss = { selected = null })
    }
}

