package com.example.timer

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.ui.screens.SettingsPage
import com.example.ui.screens.SettingsScreen
import com.example.viewmodel.LumenViewModel
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import com.example.ui.theme.LumenTheme

class PomodoroActivity : ComponentActivity() {
    private val library: LumenViewModel by viewModels()

    override fun onStop() {
        super.onStop()
        ClockWidget.refresh(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Pomodoro.load(this)
        CountdownTimer.load(this)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        val start = intent.getIntExtra("mode", 0)
        setContent {
            LumenTheme {
                var settings by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
                Surface(Modifier.fillMaxSize()) {
                    TimeScreen(start, onBack = ::finish, onSettings = { mode ->
                        settings = listOf(SettingsPage.POMODORO, SettingsPage.TIMER, SettingsPage.CLOCK)[mode]
                    })
                    settings?.let { page ->
                        SettingsScreen(
                            page = page,
                            onNavigate = { settings = it },
                            onClose = { settings = null },
                            onRescan = { library.rescanLibrary() },
                        )
                    }
                }
            }
        }
    }
}
