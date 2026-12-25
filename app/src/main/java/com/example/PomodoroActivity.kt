package com.example

import android.Manifest
import android.app.*
import android.content.*
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import com.example.playback.PlayerTools
import com.example.ui.components.LumenChip
import com.example.ui.theme.LumenTheme
import kotlinx.coroutines.delay

enum class Phase(val label: String) { FOCUS("Focus"), SHORT("Short break"), LONG("Long break") }

/** Timer state, saved so it survives the app being closed. */
object Pomodoro {
    var phase by mutableStateOf(Phase.FOCUS)
    var endAt by mutableStateOf(0L) // 0 while stopped
    var left by mutableStateOf(25 * 60_000L)
    var long by mutableStateOf(false) // 50/10 instead of 25/5
    var done by mutableStateOf(0)

    fun total(p: Phase = phase): Long = 60_000L * when (p) {
        Phase.FOCUS -> if (long) 50 else 25
        Phase.SHORT -> if (long) 10 else 5
        Phase.LONG -> if (long) 20 else 15
    }

    private fun prefs(c: Context) = c.getSharedPreferences("lumen_pomodoro", Context.MODE_PRIVATE)

    fun load(c: Context) {
        val p = prefs(c)
        long = p.getBoolean("long", false)
        phase = Phase.values()[p.getInt("phase", 0)]
        endAt = p.getLong("end", 0L)
        left = p.getLong("left", total())
        done = p.getInt("done", 0)
    }

    private fun save(c: Context) = prefs(c).edit().putBoolean("long", long).putInt("phase", phase.ordinal)
        .putLong("end", endAt).putLong("left", left).putInt("done", done).apply()

    private fun alarm(c: Context) = PendingIntent.getBroadcast(
        c, 7, Intent(c, PomodoroReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun start(c: Context) {
        endAt = System.currentTimeMillis() + left
        val manager = c.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, alarm(c))
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, alarm(c))
        }
        save(c)
    }

    private fun stop(c: Context) {
        c.getSystemService(AlarmManager::class.java).cancel(alarm(c))
        endAt = 0L
    }

    fun pause(c: Context) {
        left = (endAt - System.currentTimeMillis()).coerceAtLeast(0L)
        stop(c)
        save(c)
    }

    fun set(c: Context, next: Phase, longPreset: Boolean = long) {
        stop(c)
        long = longPreset
        phase = next
        left = total(next)
        save(c)
    }

    /** Moves to the next phase. Every fourth focus session earns the long break. */
    fun advance(c: Context) {
        if (phase == Phase.FOCUS) {
            done++
            set(c, if (done % 4 == 0) Phase.LONG else Phase.SHORT)
        } else {
            set(c, Phase.FOCUS)
        }
    }

    fun finishIfDue(c: Context) {
        if (endAt == 0L || System.currentTimeMillis() < endAt - 500L) return
        val wasFocus = phase == Phase.FOCUS
        advance(c)
        if (wasFocus) PlayerTools.pauseRequest = true
        val manager = c.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("pomodoro", "Pomodoro", NotificationManager.IMPORTANCE_HIGH),
        )
        val open = PendingIntent.getActivity(
            c, 8, Intent(c, PomodoroActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            7,
            Notification.Builder(c, "pomodoro")
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(if (wasFocus) "Focus done" else "Break over")
                .setContentText("Next: " + phase.label)
                .setContentIntent(open).setAutoCancel(true).build(),
        )
    }
}

class PomodoroReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Pomodoro.load(context)
        Pomodoro.finishIfDue(context)
    }
}

class PomodoroActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Pomodoro.load(this)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        setContent {
            LumenTheme {
                Surface(Modifier.fillMaxSize()) { PomodoroScreen(onBack = ::finish) }
            }
        }
    }
}

@Composable
private fun PomodoroScreen(onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            Pomodoro.finishIfDue(context)
            delay(200L)
        }
    }
    val running = Pomodoro.endAt > 0L
    val left = if (running) (Pomodoro.endAt - now).coerceAtLeast(0L) else Pomodoro.left
    val seconds = (left + 999) / 1000
    val fraction = (left.toFloat() / Pomodoro.total()).coerceIn(0f, 1f)
    val colors = MaterialTheme.colorScheme
    val accent = if (Pomodoro.phase == Phase.FOCUS) colors.primary else colors.tertiary

    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.Filled.Close, "Close") }
            Text("Pomodoro", style = MaterialTheme.typography.titleLarge)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Phase.values().forEach { p ->
                LumenChip(p.label, Pomodoro.phase == p, { Pomodoro.set(context, p) })
            }
        }
        Box(Modifier.widthIn(max = 340.dp).fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            val track = colors.surfaceContainerHigh
            Canvas(Modifier.fillMaxSize()) {
                val width = 18.dp.toPx()
                val inset = Offset(width / 2, width / 2)
                val arc = Size(size.width - width, size.height - width)
                drawArc(track, 0f, 360f, false, inset, arc, style = Stroke(width))
                drawArc(accent, -90f, 360f * fraction, false, inset, arc, style = Stroke(width, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("%02d:%02d".format(seconds / 60, seconds % 60), fontSize = 68.sp,
                    style = MaterialTheme.typography.displayLarge)
                Text(Pomodoro.phase.label, color = accent, style = MaterialTheme.typography.titleMedium)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(4) { i ->
                Box(Modifier.size(12.dp).clip(CircleShape)
                    .background(if (i < Pomodoro.done % 4) colors.primary else colors.surfaceContainerHigh))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            FilledTonalIconButton({ Pomodoro.set(context, Pomodoro.phase) }, Modifier.size(56.dp)) {
                Icon(Icons.Filled.Refresh, "Reset")
            }
            FilledIconButton(
                { if (running) Pomodoro.pause(context) else Pomodoro.start(context) },
                Modifier.size(88.dp),
            ) {
                Icon(if (running) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    if (running) "Pause" else "Start", Modifier.size(44.dp))
            }
            FilledTonalIconButton({ Pomodoro.advance(context) }, Modifier.size(56.dp)) {
                Icon(Icons.Filled.SkipNext, "Skip")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LumenChip("25 / 5", !Pomodoro.long, { Pomodoro.set(context, Phase.FOCUS, false) })
            LumenChip("50 / 10", Pomodoro.long, { Pomodoro.set(context, Phase.FOCUS, true) })
        }
        Text("Focus sessions completed: " + Pomodoro.done, color = colors.onSurfaceVariant)
    }
}
