package uz.efir.tv.ui

import uz.efir.tv.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import kotlinx.coroutines.delay
import uz.efir.tv.data.Categories
import uz.efir.tv.data.Channel
import uz.efir.tv.data.ChannelUi
import uz.efir.tv.data.Programme
import uz.efir.tv.data.StreamStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val timeFormat = SimpleDateFormat("HH:mm", Locale.US)
fun formatTime(ms: Long): String = timeFormat.format(Date(ms))

@Composable
fun rememberNow(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(30_000)
            value = System.currentTimeMillis()
        }
    }
    return now
}

/** Логотип каналу на світлій плитці, щоб темні логотипи було видно. */
@Composable
fun LogoTile(channel: Channel, modifier: Modifier = Modifier, size: Dp? = 56.dp, corner: Dp = 16.dp) {
    val shape = RoundedCornerShape(corner)
    val base = if (size != null) modifier.size(size) else modifier
    BoxWithConstraints(base.clip(shape).background(EfirColors.Tile), contentAlignment = Alignment.Center) {
        val pad = maxWidth * 0.12f
        if (channel.logo != null) {
            SubcomposeAsyncImage(
                model = channel.logo,
                contentDescription = channel.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(pad),
                loading = { Initials(channel) },
                error = { Initials(channel) },
            )
        } else {
            Initials(channel)
        }
    }
}

@Composable
private fun Initials(channel: Channel) {
    BoxWithConstraints(Modifier.fillMaxSize().background(EfirColors.forName(channel.name)), contentAlignment = Alignment.Center) {
        val letters = channel.name.split(' ', '-', '+').filter { it.isNotEmpty() }.take(2)
            .joinToString("") { it.take(1) }.uppercase()
        Text(
            letters,
            color = Color.White,
            fontFamily = Montserrat,
            fontWeight = FontWeight.ExtraBold,
            fontSize = (maxWidth.value / 3.2f).sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun HdBadge(modifier: Modifier = Modifier, text: String = "HD") {
    Text(
        text,
        modifier
            .border(1.dp, EfirColors.Yellow.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
            .background(EfirColors.Yellow.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        color = EfirColors.Yellow,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
    )
}

fun qualityBadge(channel: Channel): String? = when {
    channel.bestQuality >= 2160 -> "4K"
    channel.bestQuality >= 720 -> "HD"
    else -> null
}

@Composable
fun LiveBadge(modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(10.dp)).background(EfirColors.Live).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White))
        Spacer(Modifier.width(6.dp))
        Text(tr("JONLI", "ПРЯМОЙ ЭФИР"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun ProgressLine(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Color(0x22FFFFFF))) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(3.dp).clip(CircleShape).background(EfirColors.Yellow))
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, trailing: String? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 13.sp, letterSpacing = 1.sp),
            color = EfirColors.Muted,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) Text(trailing, style = MaterialTheme.typography.bodySmall, color = EfirColors.Muted)
    }
}

@Composable
fun EmptyState(title: String, subtitle: String, modifier: Modifier = Modifier, action: @Composable (() -> Unit)? = null) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = EfirColors.Muted, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            action()
        }
    }
}

@Composable
fun LoadingState(text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        CircularProgressIndicator(color = EfirColors.Yellow)
        Spacer(Modifier.height(16.dp))
        Text(text, color = EfirColors.Muted)
    }
}

fun statusText(item: ChannelUi): String = when (item.status) {
    StreamStatus.ONLINE -> tr("Onlayn", "Онлайн")
    StreamStatus.CHECKING -> tr("Tekshirilmoqda", "Проверяется")
    StreamStatus.OFFLINE -> tr("Mavjud emas", "Недоступен")
    StreamStatus.UNKNOWN -> tr("Onlayn", "Онлайн")
}

fun categoryText(channel: Channel): String =
    channel.categories.firstOrNull { it != "undefined" }?.let { Categories.title(it) } ?: tr("Umumiy", "Общий")

fun nowAndNext(list: List<Programme>?, now: Long): Pair<Programme?, Programme?> {
    if (list.isNullOrEmpty()) return null to null
    val live = list.firstOrNull { it.isLive(now) }
    val next = list.firstOrNull { it.start >= (live?.stop ?: now) }
    return live to next
}

fun plural(n: Int, one: String, few: String, many: String): String {
    val m10 = n % 10
    val m100 = n % 100
    return when {
        m10 == 1 && m100 != 11 -> one
        m10 in 2..4 && m100 !in 12..14 -> few
        else -> many
    }
}
