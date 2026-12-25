package com.example

import androidx.compose.foundation.isSystemInDarkTheme
import com.example.playback.PlayerTools
import android.graphics.Color
import android.os.Bundle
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
import com.example.ui.screens.LumenAppScreen
import com.example.ui.theme.AccentStore
import com.example.ui.theme.LumenTheme

class MainActivity : ComponentActivity() {

    private val viewModel: LumenViewModel by viewModels()

    private fun openFrom(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        intent.data?.let { viewModel.openExternal(it, intent.type) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openFrom(intent)
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) openFrom(intent)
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
            }
        }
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
