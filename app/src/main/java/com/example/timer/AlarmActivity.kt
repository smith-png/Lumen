package com.example.timer

import androidx.compose.foundation.background
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import kotlinx.coroutines.launch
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
    val time = ring.ended.ifEmpty { remember(ring) { android.text.format.DateFormat
        .format(if (TimerPrefs.is24(context)) "HH:mm" else "h:mm", Date()).toString() } }
    val enter = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(250)) }
    val leave: (String) -> Unit = { action -> scope.launch { enter.animateTo(0f, tween(200)); send(action) } }
    val view = LocalView.current
    SideEffect {
        (view.context as? android.app.Activity)?.window?.let {
            val bars = WindowCompat.getInsetsController(it, view)
            val light = scene == Scene.DAWN || scene == Scene.MOUNTAIN || (scene >= Scene.AURORA && natureDay)
            bars.isAppearanceLightStatusBars = light
            bars.isAppearanceLightNavigationBars = light
        }
    }

    SceneTheme(scene) {
        // Fades up from the sky colour, not from black.
        Box(Modifier.fillMaxSize().background(scene.low).graphicsLayer { alpha = enter.value }) {
            SceneBackground(scene, { 0.5f }, Modifier.fillMaxSize(), still = true)
            BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp)) {
                val digits = with(LocalDensity.current) {
                    minOf(maxWidth * 0.8f / clockEms(time), maxHeight * 0.34f).toSp()
                }
                Column(Modifier.align(Alignment.Center).graphicsLayer { translationY = (1f - enter.value) * 48.dp.toPx() }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(ring.detail, style = MaterialTheme.typography.titleMedium)
                    ClockDigits(time, digits, scene)
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).graphicsLayer { translationY = (1f - enter.value) * 96.dp.toPx() }.widthIn(max = 480.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    val wide = Modifier.weight(1f).height(56.dp)
                    LumenChip("Stop", true, { leave("stop") }, wide)
                    if (ring.kind == KIND_TIMER || ring.kind == KIND_ALARM) {
                        LumenChip("Snooze ${TimerPrefs.snoozeMin} min", false, { leave("snooze") }, wide)
                    }
                    if (ring.kind == KIND_POMODORO && !TimerPrefs.autoStart) {
                        LumenChip("Start " + Pomodoro.phase.label.lowercase(), false, { leave("next") }, wide)
                    }
                }
            }
        }
    }
}
