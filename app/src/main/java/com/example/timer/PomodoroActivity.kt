package com.example.timer

import android.content.Intent
import com.example.MainActivity
import com.example.ui.components.AppMenu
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
                Surface(Modifier.fillMaxSize()) {
                    // Other pages live in the main screen, so the menu hands over to it.
                    fun go(extras: Intent.() -> Unit) {
                        startActivity(
                            Intent(this@PomodoroActivity, MainActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                .apply(extras),
                        )
                        finish()
                    }
                    AppMenu(
                        current = HomeModule.TIMERS,
                        onModule = { module -> if (module != HomeModule.TIMERS) go { putExtra("module", module.name) } },
                        onHome = { go { putExtra("home", true) } },
                        onOpenSettings = { page -> go { putExtra("settings", page.name) } },
                    ) { TimeScreen(start, onBack = ::finish) }
                }
            }
        }
    }
}
