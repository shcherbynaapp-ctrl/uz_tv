package uz.efir.tv.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import uz.efir.tv.R

object EfirColors {
    // Графітова гама: майже чорне тло, м'які поверхні, один бірюзовий акцент (як кахлі Самарканда).
    // Назва Yellow лишилась від Ефіру: це головний акцентний колір.
    val Background = Color(0xFF0A0B0F)
    val Card = Color(0xFF15171D)
    val CardHigh = Color(0xFF1D2028)
    val Stroke = Color(0xFF242832)
    val Tile = Color(0xFFF2F3F6)
    val Blue = Color(0xFF2E6BE6)
    val BlueDeep = Color(0xFF15306B)
    val Yellow = Color(0xFF2CCFC0)
    val OnYellow = Color(0xFF00201D)
    val Live = Color(0xFFFF4757)
    val Online = Color(0xFF34D399)
    val Text = Color(0xFFF4F5F7)
    val Muted = Color(0xFF8A90A0)
    val Faint = Color(0xFF5B6070)

    val hero = Brush.linearGradient(
        0f to Color(0xFF0F3E45),
        1f to Color(0xFF15171D),
    )

    /** Ледь помітний кольоровий відтінок картки з тону каналу. */
    fun tint(name: String): Color = accents[(name.hashCode() and Int.MAX_VALUE) % accents.size]

    private val accents = listOf(
        Color(0xFF3B7BFF), Color(0xFFFF9F1C), Color(0xFF10B981),
        Color(0xFFEC4899), Color(0xFF8B5CF6), Color(0xFF06B6D4),
    )

    fun forName(name: String): Brush {
        val palettes = listOf(
            listOf(Color(0xFF2F6BFF), Color(0xFF14306E)),
            listOf(Color(0xFFFFB020), Color(0xFFE0611B)),
            listOf(Color(0xFF10B981), Color(0xFF047857)),
            listOf(Color(0xFFEC4899), Color(0xFF9D174D)),
            listOf(Color(0xFF8B5CF6), Color(0xFF4C1D95)),
            listOf(Color(0xFF06B6D4), Color(0xFF0E7490)),
        )
        return Brush.linearGradient(palettes[(name.hashCode() and Int.MAX_VALUE) % palettes.size])
    }
}

@OptIn(ExperimentalTextApi::class)
private fun mont(weight: Int) =
    Font(R.font.montserrat, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

val Montserrat = FontFamily(mont(400), mont(500), mont(600), mont(700), mont(800))

private val colors = darkColorScheme(
    primary = EfirColors.Yellow,
    onPrimary = EfirColors.OnYellow,
    secondary = EfirColors.Blue,
    onSecondary = Color.White,
    background = EfirColors.Background,
    onBackground = EfirColors.Text,
    surface = EfirColors.Background,
    onSurface = EfirColors.Text,
    surfaceVariant = EfirColors.Card,
    onSurfaceVariant = EfirColors.Muted,
    surfaceContainer = EfirColors.Card,
    surfaceContainerHigh = EfirColors.CardHigh,
    surfaceContainerHighest = EfirColors.CardHigh,
    surfaceContainerLow = EfirColors.Card,
    outline = EfirColors.Stroke,
    outlineVariant = EfirColors.Stroke,
    error = EfirColors.Live,
)

private val typography = Typography().let { t ->
    val h = { s: TextStyle, w: FontWeight -> s.copy(fontFamily = Montserrat, fontWeight = w) }
    t.copy(
        headlineLarge = h(t.headlineLarge, FontWeight.ExtraBold),
        headlineMedium = h(t.headlineMedium, FontWeight.ExtraBold).copy(fontSize = 28.sp, letterSpacing = (-0.5).sp),
        headlineSmall = h(t.headlineSmall, FontWeight.ExtraBold),
        titleLarge = h(t.titleLarge, FontWeight.Bold).copy(fontSize = 20.sp),
        titleMedium = h(t.titleMedium, FontWeight.Bold),
        titleSmall = h(t.titleSmall, FontWeight.Bold),
        labelLarge = t.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp),
    )
}

@Composable
fun EfirTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
