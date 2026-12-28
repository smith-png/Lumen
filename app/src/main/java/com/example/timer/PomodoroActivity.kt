package com.example.timer

import com.example.ui.components.LumenPage
import com.example.ui.screens.HomeModule
import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import com.example.ui.theme.LumenTheme

class PomodoroActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Pomodoro.load(this)
        CountdownTimer.load(this)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        val start = intent.getIntExtra("mode", 0)
        setContent {
            LumenTheme {
                Surface(Modifier.fillMaxSize()) {
                    LumenPage(HomeModule.TIMERS) { TimeScreen(start, onBack = ::finish) }
                }
            }
        }
    }
}
