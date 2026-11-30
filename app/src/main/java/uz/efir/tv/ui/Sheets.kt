package uz.efir.tv.ui

import uz.efir.tv.Lang

import uz.efir.tv.tr

import android.Manifest
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.efir.tv.EfirApp
import uz.efir.tv.data.Categories
import uz.efir.tv.data.Channel
import uz.efir.tv.data.Programme
import uz.efir.tv.data.Reminder
import uz.efir.tv.work.Reminders

/** Жовта рамка навколо елемента у фокусі (пульт Android TV, клавіатура). */
fun Modifier.focusRing(shape: Shape = RoundedCornerShape(18.dp)): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    this
        .onFocusChanged { focused = it.isFocused || it.hasFocus }
        .border(if (focused) 3.dp else 0.dp, if (focused) EfirColors.Yellow else Color.Transparent, shape)
}

/** Мерехтливий фон для заглушок під час завантаження. */
fun Modifier.shimmer(shape: Shape = RoundedCornerShape(16.dp)): Modifier = composed {
    val t = rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(
        initialValue = -400f, targetValue = 1200f,
        animationSpec = infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart),
        label = "x",
    )
    this.clip(shape).background(
        Brush.linearGradient(
            listOf(EfirColors.Card, EfirColors.CardHigh, EfirColors.Card),
            start = androidx.compose.ui.geometry.Offset(x, 0f),
            end = androidx.compose.ui.geometry.Offset(x + 400f, 200f),
        ),
    )
}

/** Меню каналу (довге натискання): дивитися, улюблені, приховати. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelMenuSheet(channel: Channel, onPlay: () -> Unit, onDismiss: () -> Unit) {
    val prefs = EfirApp.repo.prefs
    val favorites by prefs.favorites.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val fav = channel.id in favorites
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = EfirColors.Card) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LogoTile(channel, size = 64.dp, corner = 18.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(channel.name, style = MaterialTheme.typography.titleLarge)
                    Text(categoryText(channel), color = EfirColors.Muted)
                }
            }
            Spacer(Modifier.height(16.dp))
            MenuRow(Icons.Filled.PlayArrow, tr("Koʻrish", "Смотреть")) { onDismiss(); onPlay() }
            MenuRow(if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, if (fav) tr("Sevimlilardan olib tashlash", "Убрать из избранного") else tr("Sevimlilarga qoʻshish", "Добавить в избранное")) {
                prefs.toggleFavorite(channel.id); onDismiss()
            }
            MenuRow(Icons.Outlined.VisibilityOff, tr("Kanalni yashirish", "Скрыть канал")) {
                prefs.setHidden(channel.id, true)
                Toast.makeText(context, tr("Kanal yashirildi. «Yana» boʻlimida qaytarish mumkin", "Канал скрыт. Вернуть можно в разделе «Ещё»"), Toast.LENGTH_LONG).show()
                onDismiss()
            }
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).focusRing(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 14.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = EfirColors.Yellow)
        Spacer(Modifier.width(16.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Запит дозволу на сповіщення (Android 13+) і перемикання нагадування. */
@Composable
fun rememberReminderToggle(): (Channel, Programme) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<Pair<Channel, Programme>?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val p = pending ?: return@rememberLauncherForActivityResult
        pending = null
        if (granted) toggleReminder(context, p.first, p.second)
        else Toast.makeText(context, tr("Bildirishnomaga ruxsatsiz eslatma kelmaydi", "Без разрешения на уведомления напоминание не придёт"), Toast.LENGTH_LONG).show()
    }
    return { ch, p ->
        val exists = reminderKey(ch, p) in EfirApp.repo.prefs.reminders.value
        if (!exists && Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(context)) {
            pending = ch to p
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            toggleReminder(context, ch, p)
        }
    }
}

fun reminderKey(ch: Channel, p: Programme) = "${ch.id}|${p.start}"

private fun toggleReminder(context: Context, ch: Channel, p: Programme) {
    val on = Reminders.toggle(context, Reminder(ch.id, ch.name, p.start, p.title))
    Toast.makeText(
        context,
        if (on) tr("Boshlanishidan 5 daqiqa oldin, ${formatTime(p.start - 5 * 60_000)} da eslatamiz", "Напомним в ${formatTime(p.start - 5 * 60_000)}, за 5 мин до начала") else tr("Eslatma bekor qilindi", "Напоминание отменено"),
        Toast.LENGTH_SHORT,
    ).show()
}

/** Картка передачі: час, опис, жанр, нагадування. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgrammeSheet(channel: Channel, programme: Programme, onWatch: (() -> Unit)?, onDismiss: () -> Unit) {
    val reminders by EfirApp.repo.prefs.reminders.collectAsStateWithLifecycle()
    val toggle = rememberReminderToggle()
    val now = rememberNow()
    val live = programme.isLive(now)
    val future = programme.start > now
    val hasReminder = reminderKey(channel, programme) in reminders
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = EfirColors.Card) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LogoTile(channel, size = 44.dp, corner = 12.dp)
                Spacer(Modifier.width(12.dp))
                Text(channel.name, color = EfirColors.Muted, modifier = Modifier.weight(1f))
                if (live) LiveBadge()
            }
            Spacer(Modifier.height(16.dp))
            Text(programme.title, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            val day = dayLabel(programme.start, now)
            Text(
                "$day${formatTime(programme.start)} – ${formatTime(programme.stop)} · ${(programme.stop - programme.start) / 60_000} ${tr("daq", "мин")}" +
                    (programme.category?.let { " · ${Categories.title(it)}" } ?: ""),
                color = EfirColors.Yellow,
                fontWeight = FontWeight.SemiBold,
            )
            if (live) {
                Spacer(Modifier.height(10.dp))
                ProgressLine(programme.progress(now))
            }
            programme.description?.let {
                Spacer(Modifier.height(14.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = EfirColors.Text.copy(alpha = 0.85f))
            }
            Spacer(Modifier.height(20.dp))
            Row {
                if (onWatch != null && (live || !future)) {
                    Button(
                        onClick = { onDismiss(); onWatch() },
                        colors = ButtonDefaults.buttonColors(containerColor = EfirColors.Yellow, contentColor = EfirColors.OnYellow),
                        modifier = Modifier.focusRing(RoundedCornerShape(50)),
                    ) {
                        Icon(Icons.Filled.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Koʻrish", "Смотреть"), fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(12.dp))
                }
                if (future) {
                    OutlinedButton(onClick = { toggle(channel, programme) }, modifier = Modifier.focusRing(RoundedCornerShape(50))) {
                        Icon(if (hasReminder) Icons.Filled.NotificationsActive else Icons.Outlined.Notifications, null, tint = EfirColors.Yellow)
                        Spacer(Modifier.width(6.dp))
                        Text(if (hasReminder) tr("Eslatma yoqilgan", "Напоминание включено") else tr("Eslatish", "Напомнить"))
                    }
                }
            }
        }
    }
}

fun dayLabel(ms: Long, now: Long): String {
    val dayMs = 24 * 60 * 60 * 1000L
    val tz = java.util.TimeZone.getDefault()
    val d = (ms + tz.getOffset(ms)) / dayMs
    val n = (now + tz.getOffset(now)) / dayMs
    return when (d - n) {
        0L -> ""
        1L -> tr("Ertaga, ", "Завтра, ")
        -1L -> tr("Kecha, ", "Вчера, ")
        else -> java.text.SimpleDateFormat("d MMMM, ", uz.efir.tv.Lang.locale).format(java.util.Date(ms))
    }
}

/** Маленький значок "Новий". */
@Composable
fun NewBadge(modifier: Modifier = Modifier) {
    Text(
        tr("YANGI", "НОВЫЙ"),
        modifier.clip(RoundedCornerShape(6.dp)).background(EfirColors.Blue).padding(horizontal = 6.dp, vertical = 2.dp),
        color = Color.White,
        style = MaterialTheme.typography.labelSmall,
    )
}

