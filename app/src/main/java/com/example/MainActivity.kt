package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import com.example.ui.screens.LumenAppScreen
import com.example.ui.theme.AccentStore
import com.example.ui.theme.LumenTheme

class MainActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            LumenTheme {
                LumenAppScreen(windowSizeClass = windowSizeClass)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) AccentStore.syncLauncherIcon(this)
    }
}
