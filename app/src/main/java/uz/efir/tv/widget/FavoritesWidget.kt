package uz.efir.tv.widget

import uz.efir.tv.tr

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import uz.efir.tv.EfirApp
import uz.efir.tv.data.Channel
import uz.efir.tv.player.PlayerActivity
import uz.efir.tv.ui.MainActivity

/** Віджет з улюбленими каналами: натиск відкриває канал. */
class FavoritesWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = EfirApp.repo
        repo.ensureLoadedFromCache()
        val favs = repo.prefs.favorites.value.mapNotNull { repo.channel(it) }.take(8)
        val logos = favs.associate { ch -> ch.id to loadLogo(context, ch) }
        val ids = favs.map { it.id }
        provideContent { Content(context, favs, logos, ids) }
    }

    private suspend fun loadLogo(context: Context, ch: Channel): Bitmap? {
        val url = ch.logo ?: return null
        val req = ImageRequest.Builder(context).data(url).size(128).allowHardware(false).build()
        val result = context.imageLoader.execute(req)
        return (result as? SuccessResult)?.drawable?.toBitmap(128, 128)
    }

    @Composable
    private fun Content(context: Context, favs: List<Channel>, logos: Map<String, Bitmap?>, ids: List<String>) {
        Column(
            GlanceModifier.fillMaxSize().background(Color(0xFF0B0F19)).cornerRadius(24.dp).padding(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth().clickable(actionStartActivity<MainActivity>())) {
                Box(GlanceModifier.size(14.dp).background(Color(0xFF2F6BFF)).cornerRadius(4.dp)) {}
                Spacer(GlanceModifier.width(8.dp))
                Text(tr("Efir UZ · Sevimlilar", "Efir UZ · Избранное"), style = TextStyle(color = ColorProvider(Color.White), fontWeight = FontWeight.Bold, fontSize = 14.sp))
            }
            Spacer(GlanceModifier.height(10.dp))
            if (favs.isEmpty()) {
                Text(
                    tr("Kanallarni sevimlilarga qoʻshing, ular shu yerda chiqadi", "Добавьте каналы в избранное, и они появятся здесь"),
                    style = TextStyle(color = ColorProvider(Color(0xFF8D96AB)), fontSize = 13.sp),
                    modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>()),
                )
            } else {
                for (row in favs.chunked(4)) {
                    Row(GlanceModifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        for (ch in row) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = GlanceModifier.defaultWeight().clickable(
                                    androidx.glance.appwidget.action.actionStartActivity(PlayerActivity.intent(context, ch.id, ids)),
                                ),
                            ) {
                                Box(
                                    GlanceModifier.size(52.dp).background(Color(0xFFF4F5F8)).cornerRadius(14.dp).padding(6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val bmp = logos[ch.id]
                                    if (bmp != null) {
                                        Image(ImageProvider(bmp), ch.name, GlanceModifier.fillMaxSize())
                                    } else {
                                        Text(
                                            ch.name.take(2).uppercase(),
                                            style = TextStyle(color = ColorProvider(Color(0xFF14306E)), fontWeight = FontWeight.Bold),
                                        )
                                    }
                                }
                                Spacer(GlanceModifier.height(4.dp))
                                Text(ch.name, maxLines = 1, style = TextStyle(color = ColorProvider(Color(0xFFF2F4F8)), fontSize = 11.sp))
                            }
                        }
                        repeat(4 - row.size) { Spacer(GlanceModifier.defaultWeight()) }
                    }
                }
            }
        }
    }

    companion object {
        suspend fun refresh(context: Context) {
            runCatching {
                if (GlanceAppWidgetManager(context).getGlanceIds(FavoritesWidget::class.java).isNotEmpty()) {
                    FavoritesWidget().updateAll(context)
                }
            }
        }
    }
}

class FavoritesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FavoritesWidget()
}
