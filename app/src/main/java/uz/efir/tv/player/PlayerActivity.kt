package uz.efir.tv.player

import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.runtime.mutableStateOf
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import uz.efir.tv.ui.EfirTheme

@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {

    private val controllerState = mutableStateOf<PlayerController?>(null)
    private var controller: PlayerController?
        get() = controllerState.value
        set(value) { controllerState.value = value }
    private val inPip = mutableStateOf(false)
    private val overlayVisible = mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        applySystemBars(resources.configuration)
        if (savedInstanceState == null && uz.efir.tv.EfirApp.repo.prefs.settings.value.fullscreenOnOpen) setFullscreen(true)
        createController(intent)
        setContent {
            EfirTheme {
                androidx.compose.material3.Surface(color = uz.efir.tv.ui.EfirColors.Background, contentColor = uz.efir.tv.ui.EfirColors.Text) {
                controllerState.value?.let {
                    PlayerScreen(
                        it, inPip.value, overlayVisible,
                        onClose = { finish() },
                        onPip = ::enterPip,
                        onFullscreen = ::setFullscreen,
                    )
                }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val id = intent.getStringExtra(EXTRA_ID) ?: return
        val list = intent.getStringArrayListExtra(EXTRA_PLAYLIST) ?: arrayListOf(id)
        val current = controller
        if (current != null && current.playlist == list) {
            current.switchToId(id)
        } else {
            current?.release()
            createController(intent)
        }
    }

    private fun createController(intent: Intent) {
        val id = intent.getStringExtra(EXTRA_ID) ?: run { finish(); return }
        val list = intent.getStringArrayListExtra(EXTRA_PLAYLIST)?.takeIf { it.isNotEmpty() } ?: arrayListOf(id)
        controller = PlayerController(applicationContext, list, id)
        updatePipParams()
    }

    override fun onStart() {
        super.onStart()
        controller?.player?.play()
    }

    override fun onStop() {
        super.onStop()
        // У режимі "картинка в картинці" продовжуємо відтворення.
        if (!inPip.value) controller?.player?.pause()
    }

    override fun onDestroy() {
        controller?.release()
        controller = null
        super.onDestroy()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && controller?.playing == true) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip.value = isInPictureInPictureMode
        if (!isInPictureInPictureMode) applySystemBars(resources.configuration)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applySystemBars(newConfig)
    }

    private var forcedLandscape = false

    /** Кнопка "на весь екран": повертаємо в альбомну орієнтацію, а потім знову даємо волю датчику. */
    private fun setFullscreen(on: Boolean) {
        requestedOrientation = if (on) {
            forcedLandscape = true
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            val wasForced = forcedLandscape
            forcedLandscape = false
            if (wasForced) ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    private fun pipParams(): PictureInPictureParams {
        val b = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            b.setAutoEnterEnabled(true)
            b.setSeamlessResizeEnabled(true)
        }
        return b.build()
    }

    private fun updatePipParams() {
        runCatching { setPictureInPictureParams(pipParams()) }
    }

    fun enterPip() {
        if (!packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        runCatching { enterPictureInPictureMode(pipParams()) }
    }

    /** Пульт Android TV і клавіатура: вгору/вниз перемикають канал, OK показує панель. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val c = controller ?: return super.onKeyDown(keyCode, event)
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> {
                if (!overlayVisible.value) { c.previous(); return true }
            }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> {
                if (!overlayVisible.value) { c.next(); return true }
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                if (!overlayVisible.value) { overlayVisible.value = true; return true }
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> { c.togglePlay(); return true }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun applySystemBars(config: Configuration) {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            if (config.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    companion object {
        private const val EXTRA_ID = "channel_id"
        private const val EXTRA_PLAYLIST = "playlist"

        fun intent(context: Context, channelId: String, playlist: List<String>): Intent =
            Intent(context, PlayerActivity::class.java)
                .putExtra(EXTRA_ID, channelId)
                .putStringArrayListExtra(EXTRA_PLAYLIST, ArrayList(playlist.ifEmpty { listOf(channelId) }))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun start(context: Context, channelId: String, playlist: List<String>) {
            context.startActivity(intent(context, channelId, playlist))
        }
    }
}
