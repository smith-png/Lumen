package com.example.timer

import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.ui.components.LumenChip
import com.example.ui.theme.LumenTheme
import java.util.Date

/** The full-screen alarm page: a still scene, the time and the actions. */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        setContent {
            LumenTheme {
                val ring = AlarmState.current
                if (ring == null) {
                    LaunchedEffect(Unit) { finish() }
                } else {
                    TimesUp(ring, ::send)
                }
            }
        }
    }

    private fun send(action: String) {
        if (action == "next" && Build.VERSION.SDK_INT >= 26) {
            getSystemService(KeyguardManager::class.java).requestDismissKeyguard(this, null)
        }
        startService(Intent(this, AlarmService::class.java).setAction(action))
        finish()
    }
}

@Composable
private fun TimesUp(ring: Ring, send: (String) -> Unit) {
    val scene = Scene.entries.getOrElse(TimerPrefs.scene) { Scene.OFF }.takeIf { it != Scene.OFF } ?: Scene.DAWN
    val context = androidx.compose.ui.platform.LocalContext.current
    val time = android.text.format.DateFormat
        .format(if (TimerPrefs.is24(context)) "HH:mm" else "h:mm", Date()).toString()

    SceneTheme(scene) {
        Box(Modifier.fillMaxSize()) {
            SceneBackground(scene, { 0.5f }, Modifier.fillMaxSize(), still = true)
            BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp)) {
                val digits = with(LocalDensity.current) {
                    minOf(maxWidth * 0.8f / clockEms(time), maxHeight * 0.34f).toSp()
                }
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(ring.detail, style = MaterialTheme.typography.titleMedium)
                    ClockDigits(time, digits, scene)
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).widthIn(max = 480.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    val wide = Modifier.weight(1f).height(56.dp)
                    LumenChip("Stop", true, { send("stop") }, wide)
                    if (ring.kind == KIND_TIMER || ring.kind == KIND_ALARM) {
                        LumenChip("Snooze ${TimerPrefs.snoozeMin} min", false, { send("snooze") }, wide)
                    }
                    if (ring.kind == KIND_POMODORO && !TimerPrefs.autoStart) {
                        LumenChip("Start " + Pomodoro.phase.label.lowercase(), false, { send("next") }, wide)
                    }
                }
            }
        }
    }
}
