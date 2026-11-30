package uz.efir.tv.ui

import uz.efir.tv.tr

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uz.efir.tv.EfirApp
import uz.efir.tv.data.Channel
import uz.efir.tv.data.CrashReporter
import uz.efir.tv.data.UpdateChecker
import uz.efir.tv.data.UpdateInfo
import uz.efir.tv.player.PlayerActivity

private data class Tab(val title: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(tr("Bosh sahifa", "Главная"), Icons.Outlined.Home),
    Tab(tr("Kanallar", "Каналы"), Icons.Outlined.LiveTv),
    Tab(tr("Hududlar", "Регионы"), Icons.Outlined.Place),
    Tab(tr("Sevimlilar", "Избранное"), Icons.Outlined.FavoriteBorder),
    Tab(tr("Yana", "Ещё"), Icons.Outlined.Tune),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(EfirColors.Background.toArgb()),
        )
        super.onCreate(savedInstanceState)
        val repo = EfirApp.repo
        // Заставка тримається, поки не з'являться перші дані (не довше кількох секунд).
        val started = System.currentTimeMillis()
        splash.setKeepOnScreenCondition {
            repo.channels.value.isEmpty() && System.currentTimeMillis() - started < 2_500
        }
        // При кожному запуску оновлюємо список і перевіряємо, які канали працюють.
        if (savedInstanceState == null) repo.start()
        setContent { EfirTheme { EfirRoot(firstLaunch = savedInstanceState == null) } }
    }
}

/** Дії з каналом, спільні для всіх екранів. */
class ChannelActions(
    val play: (id: String, playlist: List<String>) -> Unit,
    val menu: (Channel) -> Unit,
)

@Composable
private fun EfirRoot(firstLaunch: Boolean) {
    val context = LocalContext.current
    val repo = EfirApp.repo
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var openRegion by rememberSaveable { mutableStateOf<String?>(null) }
    var guide by rememberSaveable { mutableStateOf(false) }
    var focusSearch by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<Channel?>(null) }
    var crash by remember { mutableStateOf(CrashReporter.pending(context)) }
    var update by remember { mutableStateOf<UpdateInfo?>(null) }
    val actions = remember {
        ChannelActions(
            play = { id, list -> PlayerActivity.start(context, id, list) },
            menu = { ch -> menuFor = ch },
        )
    }

    // Перевірка оновлень і автозапуск останнього каналу.
    LaunchedEffect(Unit) {
        update = withContext(Dispatchers.IO) { UpdateChecker.check() }
    }
    if (firstLaunch) {
        LaunchedEffect(Unit) {
            val s = repo.prefs.settings.value
            val last = repo.prefs.recents.value.firstOrNull() ?: return@LaunchedEffect
            if (!s.autoplayLast) return@LaunchedEffect
            // Чекаємо, поки канал з'явиться у списку.
            repeat(40) {
                if (repo.channel(last) != null) {
                    PlayerActivity.start(context, last, repo.visible.value.map { it.channel.id }.ifEmpty { listOf(last) })
                    return@LaunchedEffect
                }
                kotlinx.coroutines.delay(250)
            }
        }
    }

    BackHandler(enabled = guide) { guide = false }
    BackHandler(enabled = !guide && openRegion != null) { openRegion = null }
    BackHandler(enabled = !guide && openRegion == null && tab != 0) { tab = 0 }

    val selectTab: (Int) -> Unit = { tab = it; openRegion = null; guide = false }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 720.dp
        Scaffold(
            containerColor = EfirColors.Background,
            bottomBar = {
                if (!wide) {
                    Box {
                        NavigationBar(containerColor = EfirColors.Card, tonalElevation = 0.dp) {
                            tabs.forEachIndexed { index, t ->
                                NavigationBarItem(
                                    selected = tab == index && !guide,
                                    onClick = { selectTab(index) },
                                    icon = { Icon(t.icon, contentDescription = null) },
                                    label = { Text(t.title, maxLines = 1) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = EfirColors.Yellow,
                                        selectedTextColor = EfirColors.Yellow,
                                        unselectedIconColor = EfirColors.Muted,
                                        unselectedTextColor = EfirColors.Muted,
                                        indicatorColor = EfirColors.Yellow.copy(alpha = 0.14f),
                                    ),
                                )
                            }
                        }
                    }
                }
            },
        ) { padding ->
            Row(Modifier.fillMaxSize().padding(padding)) {
                if (wide) {
                    // Планшети і телевізори: бічна панель замість нижньої.
                    NavigationRail(containerColor = EfirColors.Background, modifier = Modifier.fillMaxHeight()) {
                        Spacer(Modifier.height(12.dp))
                        BrandMark(40)
                        Spacer(Modifier.height(20.dp))
                        tabs.forEachIndexed { index, t ->
                            NavigationRailItem(
                                selected = tab == index && !guide,
                                onClick = { selectTab(index) },
                                icon = { Icon(t.icon, contentDescription = null) },
                                label = { Text(t.title) },
                                modifier = Modifier.focusRing(),
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = EfirColors.Yellow,
                                    selectedTextColor = EfirColors.Yellow,
                                    unselectedIconColor = EfirColors.Muted,
                                    unselectedTextColor = EfirColors.Muted,
                                    indicatorColor = EfirColors.Card,
                                ),
                            )
                        }
                    }
                    VerticalDivider(color = EfirColors.Stroke)
                }
                val screen = when {
                    guide -> "guide"
                    openRegion != null -> "region:$openRegion"
                    else -> "tab:$tab"
                }
                AnimatedContent(
                    targetState = screen,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "screen",
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) { s ->
                    val m = Modifier.fillMaxSize()
                    when {
                        s == "guide" -> GuideScreen(actions, m, onBack = { guide = false })
                        s.startsWith("region:") -> RegionScreen(s.removePrefix("region:"), actions, m, onBack = { openRegion = null })
                        s == "tab:0" -> HomeScreen(actions, m, onSearch = { focusSearch = true; selectTab(1) }, onGuide = { guide = true })
                        s == "tab:1" -> ChannelsScreen(actions, m, focusSearch = focusSearch, onSearchFocused = { focusSearch = false })
                        s == "tab:2" -> RegionsScreen(m, openRegion = { openRegion = it })
                        s == "tab:3" -> FavoritesScreen(actions, m, openChannels = { selectTab(1) })
                        else -> MoreScreen(m, onGuide = { guide = true })
                    }
                }
            }
        }
    }

    menuFor?.let { ch ->
        ChannelMenuSheet(ch, onPlay = { actions.play(ch.id, repo.visible.value.map { it.channel.id }) }, onDismiss = { menuFor = null })
    }

    crash?.let { report ->
        AlertDialog(
            onDismissRequest = { CrashReporter.clear(context); crash = null },
            containerColor = EfirColors.Card,
            title = { Text(tr("Oxirgi safar ilova xato bilan yopildi", "В прошлый раз приложение закрылось с ошибкой")) },
            text = { Text(tr("Xatoni tezroq tuzatishimiz uchun dasturchiga hisobot yuboring. Hisobotda faqat texnik maʼlumotlar bor, shaxsiy maʼlumotlar yoʻq.", "Отправьте отчёт разработчику, чтобы мы быстрее это исправили. В отчёте только технические данные, без личной информации.")) },
            confirmButton = {
                TextButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, tr("Efir UZ xato hisoboti", "Отчёт об ошибке Efir UZ"))
                        .putExtra(Intent.EXTRA_TEXT, report)
                    context.startActivity(Intent.createChooser(send, tr("Hisobot yuborish", "Отправить отчёт")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    CrashReporter.clear(context)
                    crash = null
                }) { Text(tr("Yuborish", "Отправить"), color = EfirColors.Yellow) }
            },
            dismissButton = {
                TextButton(onClick = { CrashReporter.clear(context); crash = null }) { Text(tr("Yoʻq", "Нет"), color = EfirColors.Muted) }
            },
        )
    }

    if (crash == null) update?.let { u ->
        AlertDialog(
            onDismissRequest = { update = null },
            containerColor = EfirColors.Card,
            title = { Text(tr("Yangi versiya mavjud: ${u.versionName}", "Доступна новая версия ${u.versionName}")) },
            text = { Text(u.notes.ifBlank { tr("Tuzatishlar va yangi imkoniyatlar uchun ilovani yangilang.", "Обновите приложение, чтобы получить исправления и новые возможности.") }) },
            confirmButton = {
                TextButton(onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.apkUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    update = null
                }) { Text(tr("Yuklab olish", "Скачать"), color = EfirColors.Yellow) }
            },
            dismissButton = { TextButton(onClick = { update = null }) { Text(tr("Keyinroq", "Позже"), color = EfirColors.Muted) } },
        )
    }
}

