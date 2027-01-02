package com.example

import androidx.compose.foundation.isSystemInDarkTheme
import com.example.playback.PlayerTools
import android.graphics.Color
import android.os.Bundle
import android.media.AudioManager
import android.view.KeyEvent
import com.example.data.PlayerPrefs
import android.content.Intent
import androidx.activity.viewModels
import com.example.viewmodel.LumenViewModel
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.LaunchedEffect
import com.example.ui.screens.HomeRoute
import com.example.ui.screens.LumenAppScreen
import com.example.ui.theme.AccentStore
import com.example.ui.theme.LumenTheme

class MainActivity : ComponentActivity() {

    private val viewModel: LumenViewModel by viewModels()

    private fun openFrom(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val link = intent.data
        if (link?.scheme == "https") {
            val room = link.getQueryParameter("room").orEmpty().uppercase()
            if (room.length == 6 && com.example.together.Together.useLink(link.toString())) com.example.together.Together.joinCode = room
            return
        }
        val knownId = intent.getLongExtra("media_id", 0L)
        intent.data?.let { viewModel.openExternal(it, intent.type, knownId) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openFrom(intent)
        HomeRoute.read(intent)
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            openFrom(intent)
            HomeRoute.read(intent)
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            val amoled = AccentStore.amoled
            val mode = AccentStore.themeMode
            val system = isSystemInDarkTheme()
            LaunchedEffect(amoled, mode, system) {
                val dark = mode == "Dark" || (mode == "System" && (system || amoled))
                val style = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            LumenTheme {
                LumenAppScreen(windowSizeClass = windowSizeClass)
                com.example.ui.screens.PinnedGraph()
                com.example.together.JoinHost()
            }
        }
    }

    /** Keyboard controls while a video is full screen. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (PlayerTools.videoSize == null || event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) {
            return super.dispatchKeyEvent(event)
        }
        val down = event.action == KeyEvent.ACTION_DOWN
        when (event.keyCode) {
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_K ->
                if (down && event.repeatCount == 0) PlayerTools.toggleRequest = true
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_J -> if (down) seekBy(-PlayerPrefs.seekStep)
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_L -> if (down) seekBy(PlayerPrefs.seekStep)
            KeyEvent.KEYCODE_DPAD_UP -> if (down) volume(AudioManager.ADJUST_RAISE)
            KeyEvent.KEYCODE_DPAD_DOWN -> if (down) volume(AudioManager.ADJUST_LOWER)
            else -> return super.dispatchKeyEvent(event)
        }
        return true
    }

    private fun seekBy(seconds: Int) {
        val target = (PlayerTools.positionMs + seconds * 1000L).coerceAtLeast(0L)
        PlayerTools.seekRequest = target
        PlayerTools.positionMs = target
    }

    private fun volume(direction: Int) {
        getSystemService(AudioManager::class.java)
            .adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        com.example.wellbeing.Wellbeing.touched()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (PlayerTools.isPlaying) PlayerTools.enterPip(this)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) AccentStore.syncLauncherIcon(this)
    }
}
