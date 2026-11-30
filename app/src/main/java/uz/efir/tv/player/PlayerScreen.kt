package uz.efir.tv.player

import uz.efir.tv.tr

import android.content.res.Configuration
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import uz.efir.tv.EfirApp
import uz.efir.tv.data.Channel
import uz.efir.tv.data.Programme
import uz.efir.tv.ui.EfirColors
import uz.efir.tv.ui.HdBadge
import uz.efir.tv.ui.LiveBadge
import uz.efir.tv.ui.LogoTile
import uz.efir.tv.ui.ProgressLine
import uz.efir.tv.ui.SectionLabel
import uz.efir.tv.ui.ProgrammeSheet
import uz.efir.tv.ui.categoryText
import uz.efir.tv.ui.focusRing
import uz.efir.tv.ui.formatTime
import uz.efir.tv.ui.nowAndNext
import uz.efir.tv.ui.qualityBadge
import uz.efir.tv.ui.rememberNow
import kotlin.math.abs

private val resizeModes = listOf(
    AspectRatioFrameLayout.RESIZE_MODE_FIT to tr("Sigʻdirish", "Вписать"),
    AspectRatioFrameLayout.RESIZE_MODE_ZOOM to tr("Toʻldirish", "Заполнить"),
    AspectRatioFrameLayout.RESIZE_MODE_FILL to tr("Choʻzish", "Растянуть"),
)

class PlayerUiState {
    var resizeIndex by mutableIntStateOf(0)
    var hint by mutableStateOf<String?>(null)
    fun cycleResize() {
        resizeIndex = (resizeIndex + 1) % resizeModes.size
        hint = resizeModes[resizeIndex].second
    }
}

@Composable
fun PlayerScreen(
    controller: PlayerController,
    inPip: Boolean,
    overlay: MutableState<Boolean>,
    onClose: () -> Unit,
    onPip: () -> Unit,
    onFullscreen: (Boolean) -> Unit,
) {
    val ui = remember { PlayerUiState() }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    LaunchedEffect(ui.hint) { if (ui.hint != null) { delay(1_200); ui.hint = null } }

    when {
        inPip -> Box(Modifier.fillMaxSize().background(Color.Black)) { VideoSurface(controller, ui, small = true) }
        landscape -> FullscreenPlayer(controller, ui, overlay, onExit = { onFullscreen(false) }, onPip = onPip)
        else -> PortraitPlayer(controller, ui, onClose = onClose, onPip = onPip, onFullscreen = { onFullscreen(true) })
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun BoxScope.VideoSurface(controller: PlayerController, ui: PlayerUiState, small: Boolean = false) {
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                useController = false
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                keepScreenOn = true
                player = controller.player
            }
        },
        update = { view ->
            if (view.player !== controller.player) view.player = controller.player
            view.resizeMode = resizeModes[ui.resizeIndex].first
        },
        onRelease = { it.player = null },
        modifier = Modifier.fillMaxSize(),
    )
    if (controller.buffering && controller.error == null) {
        CircularProgressIndicator(Modifier.align(Alignment.Center).size(if (small) 24.dp else 44.dp), color = EfirColors.Yellow)
    }
    ui.hint?.let {
        Text(
            it,
            Modifier.align(Alignment.Center).clip(RoundedCornerShape(12.dp)).background(Color(0xAA000000)).padding(horizontal = 16.dp, vertical = 8.dp),
            color = Color.White,
        )
    }
}

@Composable
private fun BoxScope.ErrorOverlay(controller: PlayerController, compact: Boolean) {
    val message = controller.error ?: return
    Column(
        Modifier.align(Alignment.Center).clip(RoundedCornerShape(20.dp)).background(Color(0xE6151A26)).padding(if (compact) 14.dp else 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, style = MaterialTheme.typography.titleSmall, color = Color.White)
        if (!compact) {
            Text(
                tr("Ehtimol, telekanal oqimni vaqtincha oʻchirgan.", "Возможно, вещатель временно отключил поток."),
                style = MaterialTheme.typography.bodySmall,
                color = EfirColors.Muted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { controller.retry() }) { Text(tr("Qayta urinish", "Повторить")) }
            Button(
                onClick = { controller.next() },
                colors = ButtonDefaults.buttonColors(containerColor = EfirColors.Yellow, contentColor = EfirColors.OnYellow),
            ) { Text(tr("Keyingi", "Дальше")) }
        }
    }
}

// ---------------------------------------------------------------- Вертикальний екран

@Composable
private fun PortraitPlayer(
    controller: PlayerController,
    ui: PlayerUiState,
    onClose: () -> Unit,
    onPip: () -> Unit,
    onFullscreen: () -> Unit,
) {
    val repo = EfirApp.repo
    val epg by repo.epg.collectAsStateWithLifecycle()
    val visible by repo.visible.collectAsStateWithLifecycle()
    val favorites by repo.prefs.favorites.collectAsStateWithLifecycle()
    val now = rememberNow()
    val reminders by repo.prefs.reminders.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<Programme?>(null) }
    var controls by remember { mutableStateOf(true) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(controls, tick) { if (controls) { delay(3_500); controls = false } }
    LaunchedEffect(controller.index) { controls = true; tick++ }

    val channel = controller.channel
    val schedule = epg.programmes[controller.channelId].orEmpty().filter { it.stop > now }.take(12)
    val okIds = remember(visible) { visible.map { it.channel.id }.toSet() }
    val others = remember(controller.playlist, controller.index, okIds) {
        controller.playlist.filter { it != controller.channelId && it in okIds }.mapNotNull { repo.channel(it) }
    }

    PortraitSheet(channel, selected) { selected = null }
    Column(Modifier.fillMaxSize().background(EfirColors.Background).statusBarsPadding()) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { controls = !controls; tick++ },
                        onDoubleTap = { onFullscreen() },
                    )
                },
        ) {
            VideoSurface(controller, ui)
            ErrorOverlay(controller, compact = true)
            androidx.compose.animation.AnimatedVisibility(visible = controls && controller.error == null, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().background(Color(0x55000000))) {
                    CircleIcon(Modifier.align(Alignment.TopStart).padding(10.dp), onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Orqaga", "Назад"), tint = Color.White)
                    }
                    Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically) {
                        CircleIcon(onClick = { controller.previous(); tick++ }) { Icon(Icons.Filled.SkipPrevious, tr("Oldingi", "Предыдущий"), tint = Color.White) }
                        Spacer(Modifier.width(24.dp))
                        Box(
                            Modifier.size(60.dp).clip(CircleShape).background(EfirColors.Yellow).clickable { controller.togglePlay(); tick++ },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (controller.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                tr("Pauza", "Пауза"),
                                tint = EfirColors.OnYellow,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                        Spacer(Modifier.width(24.dp))
                        CircleIcon(onClick = { controller.next(); tick++ }) { Icon(Icons.Filled.SkipNext, tr("Keyingi", "Следующий"), tint = Color.White) }
                    }
                    LiveBadge(Modifier.align(Alignment.BottomStart).padding(12.dp))
                    CircleIcon(Modifier.align(Alignment.BottomEnd).padding(10.dp), onFullscreen) {
                        Icon(Icons.Filled.Fullscreen, tr("Toʻliq ekran", "На весь экран"), tint = Color.White)
                    }
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp, top = 16.dp,
                bottom = 16.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (channel != null) {
                full { InfoRow(channel, controller, channel.id in favorites, ui, onPip) }
            }
            full { SectionLabel(tr("Dastur", "Программа"), Modifier.padding(top = 12.dp)) }
            if (schedule.isEmpty()) {
                full {
                    Text(
                        if (epg.loading) tr("Dastur yuklanmoqda…", "Загружаем программу…") else tr("Bu kanal uchun hozircha jadval yoʻq.", "Для этого канала расписания пока нет."),
                        color = EfirColors.Muted,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
            } else {
                for (p in schedule) full {
                    ProgrammeItem(p, now, reminded = "${controller.channelId}|${p.start}" in reminders) { selected = p }
                }
            }
            if (others.isNotEmpty()) {
                full { SectionLabel(tr("Boshqa kanallar", "Другие каналы"), Modifier.padding(top = 16.dp)) }
                items(others, key = { it.id }) { ch ->
                    Column(
                        Modifier.clip(RoundedCornerShape(16.dp)).focusRing(RoundedCornerShape(16.dp)).clickable { controller.switchToId(ch.id) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        LogoTile(ch, Modifier.fillMaxWidth().aspectRatio(1f), size = null, corner = 18.dp)
                        Spacer(Modifier.height(6.dp))
                        Text(ch.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun PortraitSheet(channel: Channel?, selected: Programme?, onDismiss: () -> Unit) {
    if (channel != null && selected != null) ProgrammeSheet(channel, selected, onWatch = null, onDismiss = onDismiss)
}

private fun LazyGridScope.full(content: @Composable () -> Unit) {
    item(span = { GridItemSpan(maxLineSpan) }) { content() }
}

@Composable
private fun InfoRow(channel: Channel, controller: PlayerController, isFavorite: Boolean, ui: PlayerUiState, onPip: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        LogoTile(channel, size = 60.dp, corner = 18.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(channel.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val parts = listOfNotNull(
                if (controller.error != null) tr("Mavjud emas", "Недоступен") else tr("Onlayn", "Онлайн"),
                categoryText(channel),
                controller.resolution.ifEmpty { null } ?: qualityBadge(channel),
            )
            Text(parts.joinToString(" · "), color = EfirColors.Muted, style = MaterialTheme.typography.bodyMedium)
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, tr("Yana", "Ещё"), tint = EfirColors.Text) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                channel.streams.forEachIndexed { i, s ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                tr("Manba ${i + 1}", "Источник ${i + 1}") + (s.quality?.let { " · $it" } ?: "") +
                                    if (i == controller.streamIndex) "  ✓" else "",
                            )
                        },
                        onClick = { menu = false; controller.playCurrent(i) },
                    )
                }
                DropdownMenuItem(
                    text = { Text(tr("Format: ${resizeModes[ui.resizeIndex].second}", "Формат: ${resizeModes[ui.resizeIndex].second}")) },
                    leadingIcon = { Icon(Icons.Filled.AspectRatio, null) },
                    onClick = { ui.cycleResize() },
                )
                DropdownMenuItem(
                    text = { Text(tr("Rasm ichida rasm", "Картинка в картинке")) },
                    leadingIcon = { Icon(Icons.Filled.PictureInPictureAlt, null) },
                    onClick = { menu = false; onPip() },
                )
            }
        }
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(EfirColors.Card).clickable { EfirApp.repo.prefs.toggleFavorite(channel.id) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                tr("Sevimlilar", "Избранное"),
                tint = EfirColors.Yellow,
            )
        }
    }
}

@Composable
private fun ProgrammeItem(p: Programme, now: Long, reminded: Boolean, onClick: () -> Unit) {
    val live = p.isLive(now)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .focusRing(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .then(if (live) Modifier.background(EfirColors.Card).border(1.dp, EfirColors.Yellow.copy(alpha = 0.5f), RoundedCornerShape(16.dp)) else Modifier)
            .padding(horizontal = if (live) 14.dp else 4.dp, vertical = if (live) 12.dp else 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                formatTime(p.start),
                color = if (live) EfirColors.Yellow else EfirColors.Muted,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(56.dp),
            )
            if (live) {
                Text(tr("HOZIR", "СЕЙЧАС"), color = EfirColors.Yellow, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Spacer(Modifier.width(8.dp))
            }
            Text(
                p.title,
                fontWeight = if (live) FontWeight.SemiBold else FontWeight.Normal,
                color = if (live) EfirColors.Text else EfirColors.Text.copy(alpha = 0.85f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (reminded) Icon(Icons.Filled.NotificationsActive, tr("Eslatma", "Напоминание"), tint = EfirColors.Yellow, modifier = Modifier.size(18.dp))
        }
        if (live) {
            p.description?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = EfirColors.Muted, maxLines = 3, modifier = Modifier.padding(top = 6.dp))
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProgressLine(p.progress(now), Modifier.weight(1f))
                Spacer(Modifier.width(10.dp))
                Text(tr("${formatTime(p.stop)} gacha", "до ${formatTime(p.stop)}"), style = MaterialTheme.typography.bodySmall, color = EfirColors.Muted)
            }
        }
    }
}

@Composable
private fun CircleIcon(modifier: Modifier = Modifier, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier.size(46.dp).clip(CircleShape).background(Color(0x66000000)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

// ---------------------------------------------------------------- Повний екран

@Composable
private fun FullscreenPlayer(
    controller: PlayerController,
    ui: PlayerUiState,
    overlay: MutableState<Boolean>,
    onExit: () -> Unit,
    onPip: () -> Unit,
) {
    val repo = EfirApp.repo
    val epg by repo.epg.collectAsStateWithLifecycle()
    val favorites by repo.prefs.favorites.collectAsStateWithLifecycle()
    val now = rememberNow()
    var showList by remember { mutableStateOf(false) }
    var interaction by remember { mutableIntStateOf(0) }
    val channel = controller.channel
    val (live, next) = nowAndNext(epg.programmes[controller.channelId], now)
    fun poke() { interaction++ }

    LaunchedEffect(overlay.value, interaction, showList, controller.error) {
        if (overlay.value && !showList && controller.error == null) {
            delay(4_000)
            overlay.value = false
        }
    }
    LaunchedEffect(controller.index) { overlay.value = true; poke() }

    BackHandler(enabled = showList) { showList = false }
    BackHandler(enabled = !showList) { onExit() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { overlay.value = !overlay.value; poke() },
                    onDoubleTap = { ui.cycleResize() },
                )
            }
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { if (abs(total) > 120f) { if (total < 0) controller.next() else controller.previous() } },
                    onVerticalDrag = { _, dy -> total += dy },
                )
            },
    ) {
        VideoSurface(controller, ui)
        ErrorOverlay(controller, compact = false)

        AnimatedVisibility(overlay.value, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onExit) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Orqaga", "Назад"), tint = Color.White) }
                    if (channel != null) {
                        Spacer(Modifier.width(8.dp))
                        LogoTile(channel, size = 48.dp, corner = 14.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    channel.name,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Spacer(Modifier.width(10.dp))
                                LiveBadge()
                                (controller.resolution.ifEmpty { null } ?: qualityBadge(channel))?.let {
                                    Spacer(Modifier.width(8.dp)); HdBadge(text = it)
                                }
                            }
                            if (live != null) {
                                Spacer(Modifier.height(6.dp))
                                Text("${formatTime(live.start)}  ${live.title}", color = Color.White.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(6.dp))
                                ProgressLine(live.progress(now), Modifier.widthIn(max = 420.dp))
                                next?.let {
                                    Spacer(Modifier.height(4.dp))
                                    Text(tr("Keyin ${formatTime(it.start)}  ${it.title}", "Далее ${formatTime(it.start)}  ${it.title}"), color = EfirColors.Muted, fontSize = 13.sp, maxLines = 1)
                                }
                            }
                        }
                        val fav = channel.id in favorites
                        IconButton(onClick = { repo.prefs.toggleFavorite(channel.id); poke() }) {
                            Icon(if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, tr("Sevimlilar", "Избранное"), tint = if (fav) EfirColors.Yellow else Color.White)
                        }
                    } else Spacer(Modifier.weight(1f))
                }

                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                        .padding(horizontal = 32.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(formatTime(now), color = Color.White.copy(alpha = 0.8f))
                    Spacer(Modifier.weight(1f))
                    CircleIcon(onClick = { controller.previous(); poke() }) { Icon(Icons.Filled.SkipPrevious, tr("Oldingi", "Предыдущий"), tint = Color.White) }
                    Spacer(Modifier.width(18.dp))
                    Box(
                        Modifier.size(64.dp).clip(CircleShape).background(EfirColors.Yellow).clickable { controller.togglePlay(); poke() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (controller.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, tr("Pauza", "Пауза"), tint = EfirColors.OnYellow, modifier = Modifier.size(34.dp))
                    }
                    Spacer(Modifier.width(18.dp))
                    CircleIcon(onClick = { controller.next(); poke() }) { Icon(Icons.Filled.SkipNext, tr("Keyingi", "Следующий"), tint = Color.White) }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { ui.cycleResize(); poke() }) { Icon(Icons.Filled.AspectRatio, tr("Format", "Формат"), tint = Color.White) }
                    IconButton(onClick = onPip) { Icon(Icons.Filled.PictureInPictureAlt, tr("Rasm ichida rasm", "Картинка в картинке"), tint = Color.White) }
                    IconButton(onClick = { showList = true; poke() }) { Icon(Icons.AutoMirrored.Filled.List, tr("Kanallar roʻyxati", "Список каналов"), tint = Color.White) }
                    IconButton(onClick = onExit) { Icon(Icons.Filled.FullscreenExit, tr("Kichraytirish", "Свернуть"), tint = Color.White) }
                }
            }
        }

        AnimatedVisibility(
            showList,
            enter = slideInHorizontally { it },
            exit = slideOutHorizontally { it },
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = (controller.index - 2).coerceAtLeast(0))
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxHeight().width(360.dp).background(Color(0xF00B0F19)),
                contentPadding = PaddingValues(vertical = 16.dp),
            ) {
                itemsIndexed(controller.playlist, key = { _, id -> id }) { i, id ->
                    val ch = repo.channel(id) ?: return@itemsIndexed
                    val current = i == controller.index
                    val nowProg = epg.programmes[id]?.firstOrNull { it.isLive(now) }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (current) EfirColors.CardHigh else Color.Transparent)
                            .clickable { controller.switchTo(i); showList = false }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LogoTile(ch, size = 44.dp, corner = 12.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(ch.name, color = if (current) EfirColors.Yellow else Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            nowProg?.let { Text(it.title, fontSize = 12.sp, color = EfirColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        }
                    }
                }
            }
        }
    }
}
