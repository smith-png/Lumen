package com.example.timer

import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.LumenChip
import com.example.ui.theme.LumenTheme
import java.util.Date

/** The full-screen "Time's Up!" page, in the immersive style. */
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
    var sun by remember { mutableFloatStateOf(0.05f) }
    LaunchedEffect(Unit) { sun = 0.5f } // the sky eases the sun up to here
    val motion = rememberInfiniteTransition(label = "alarm")
    val wave by motion.animateFloat(
        0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "rings",
    )
    val pulse by motion.animateFloat(
        0.96f, 1.06f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse",
    )
    val context = androidx.compose.ui.platform.LocalContext.current
    val time = android.text.format.DateFormat
        .format(if (TimerPrefs.is24(context)) "HH:mm" else "h:mm", Date()).toString()

    SceneTheme(scene) {
        val accent = MaterialTheme.colorScheme.primary
        Box(Modifier.fillMaxSize()) {
            SceneBackground(scene, { sun }, Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                repeat(3) { i ->
                    val p = (wave + i / 3f) % 1f
                    drawCircle(
                        accent.copy(alpha = (1f - p) * 0.45f),
                        radius = size.minDimension * (0.2f + 0.45f * p),
                        style = Stroke(3.dp.toPx()),
                    )
                }
            }
            BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp)) {
                val digits = with(LocalDensity.current) {
                    minOf(maxWidth * 0.8f / clockEms(time), maxHeight * 0.34f).toSp()
                }
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "Time's Up!",
                        Modifier.graphicsLayer { scaleX = pulse; scaleY = pulse },
                        color = accent,
                        fontSize = 44.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    ClockDigits(time, digits, scene)
                    Text(ring.detail, color = accent, style = MaterialTheme.typography.titleLarge)
                }
                Row(
                    Modifier.align(Alignment.BottomCenter),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    LumenChip("Stop", true, { send("stop") })
                    if (ring.kind == KIND_TIMER) {
                        LumenChip("Snooze ${TimerPrefs.snoozeMin} min", false, { send("snooze") })
                    }
                    if (ring.kind == KIND_POMODORO && !TimerPrefs.autoStart) {
                        LumenChip("Start " + Pomodoro.phase.label.lowercase(), false, { send("next") })
                    }
                }
            }
        }
    }
}
