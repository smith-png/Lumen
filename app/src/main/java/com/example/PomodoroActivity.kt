package com.example

import com.example.ui.icons.Ph
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.saveable.rememberSaveable
import kotlin.math.ceil
import java.util.Date
import android.text.format.DateFormat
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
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
        CountdownTimer.load(context)
        CountdownTimer.finishIfDue(context)
    }
}

/** The plain countdown timer, saved like the Pomodoro one. */
object CountdownTimer {
    var endAt by mutableStateOf(0L) // 0 while stopped
    var left by mutableStateOf(5 * 60_000L)
    var total by mutableStateOf(5 * 60_000L)

    private fun prefs(c: Context) = c.getSharedPreferences("lumen_timer", Context.MODE_PRIVATE)

    fun load(c: Context) {
        val p = prefs(c)
        total = p.getLong("total", 5 * 60_000L)
        left = p.getLong("left", total)
        endAt = p.getLong("end", 0L)
    }

    private fun save(c: Context) =
        prefs(c).edit().putLong("total", total).putLong("left", left).putLong("end", endAt).apply()

    private fun alarm(c: Context) = PendingIntent.getBroadcast(
        c, 9, Intent(c, PomodoroReceiver::class.java),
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

    fun pause(c: Context) {
        left = (endAt - System.currentTimeMillis()).coerceIn(0L, left)
        c.getSystemService(AlarmManager::class.java).cancel(alarm(c))
        endAt = 0L
        save(c)
    }

    /** Stops the timer and sets a new length, between 1 and 180 minutes. */
    fun set(c: Context, length: Long = total) {
        c.getSystemService(AlarmManager::class.java).cancel(alarm(c))
        endAt = 0L
        total = length.coerceIn(60_000L, 180 * 60_000L)
        left = total
        save(c)
    }

    fun finishIfDue(c: Context) {
        if (endAt == 0L || System.currentTimeMillis() < endAt - 500L) return
        set(c)
        val manager = c.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("timer", "Timer", NotificationManager.IMPORTANCE_HIGH),
        )
        val open = PendingIntent.getActivity(
            c, 10, Intent(c, PomodoroActivity::class.java).putExtra("mode", 1), PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            9,
            Notification.Builder(c, "timer")
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Timer done")
                .setContentIntent(open).setAutoCancel(true).build(),
        )
    }
}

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
                Surface(Modifier.fillMaxSize()) { TimeScreen(start, onBack = ::finish) }
            }
        }
    }
}

private val TimeFont = FontFamily(Font(R.font.syne_regular, FontWeight.Normal))

/** Time left, rounded up. Capped at the saved value, because [now] can be slightly old right after Start. */
private fun remaining(endAt: Long, saved: Long, now: Long) =
    if (endAt > 0L) (endAt - now).coerceIn(0L, saved) else saved

private fun clockText(millis: Long): String {
    val s = (millis + 999) / 1000
    return "%02d:%02d".format(s / 60, s % 60)
}

@Composable
private fun TimeScreen(start: Int, onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    var mode by rememberSaveable { mutableIntStateOf(start) } // 0 Pomodoro, 1 Timer, 2 Clock
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            Pomodoro.finishIfDue(context)
            CountdownTimer.finishIfDue(context)
            delay(200L)
        }
    }
    // Timer stays awake while counting; Clock stays awake while open.
    val view = LocalView.current
    val awake = mode == 2 || (mode == 1 && CountdownTimer.endAt > 0L)
    DisposableEffect(view, awake) {
        view.keepScreenOn = awake
        onDispose { view.keepScreenOn = false }
    }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Ph.X, "Close") }
            Text(listOf("Pomodoro", "Timer", "Clock")[mode], style = MaterialTheme.typography.titleLarge)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Pomodoro", "Timer", "Clock").forEachIndexed { i, label ->
                LumenChip(label, mode == i, { mode = i })
            }
        }
        when (mode) {
            0 -> PomodoroMode(context, now)
            1 -> TimerMode(context, now)
            else -> ClockMode(context, now)
        }
    }
}

/** Sixty ticks around the digits; the lit ones show how much is left. */
@Composable
private fun Dial(fraction: Float, accent: Color, content: @Composable ColumnScope.() -> Unit) {
    val track = MaterialTheme.colorScheme.outlineVariant
    Box(
        Modifier.widthIn(max = 340.dp).fillMaxWidth().aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val lit = ceil(60 * fraction.coerceIn(0f, 1f)).toInt()
            repeat(60) { i ->
                val length = (if (i % 5 == 0) 18 else 10).dp.toPx()
                rotate(i * 6f) {
                    drawLine(
                        if (i < lit) accent else track,
                        Offset(center.x, 2.dp.toPx()),
                        Offset(center.x, 2.dp.toPx() + length),
                        3.dp.toPx(),
                        StrokeCap.Round,
                    )
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

@Composable
private fun Digits(text: String, size: Int = 64) {
    Text(
        text,
        fontFamily = TimeFont,
        fontSize = size.sp,
        maxLines = 1,
        softWrap = false,
        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
    )
}

@Composable
private fun Controls(running: Boolean, onToggle: () -> Unit, onReset: () -> Unit, onSkip: (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        FilledTonalIconButton(onReset, Modifier.size(56.dp)) { Icon(Ph.ArrowCounterClockwise, "Reset") }
        FilledIconButton(onToggle, Modifier.size(88.dp)) {
            Icon(if (running) Ph.PauseFill else Ph.PlayFill, if (running) "Pause" else "Start", Modifier.size(38.dp))
        }
        if (onSkip != null) {
            FilledTonalIconButton(onSkip, Modifier.size(56.dp)) { Icon(Ph.SkipForwardFill, "Skip") }
        } else {
            Spacer(Modifier.size(56.dp)) // keeps Play centred
        }
    }
}

@Composable
private fun PomodoroMode(context: Context, now: Long) {
    val colors = MaterialTheme.colorScheme
    val running = Pomodoro.endAt > 0L
    val left = remaining(Pomodoro.endAt, Pomodoro.left, now)
    val accent = if (Pomodoro.phase == Phase.FOCUS) colors.primary else colors.tertiary

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Phase.values().forEach { p ->
            LumenChip(p.label, Pomodoro.phase == p, { Pomodoro.set(context, p) })
        }
    }
    Dial(left.toFloat() / Pomodoro.total(), accent) {
        Digits(clockText(left))
        Text(Pomodoro.phase.label, color = accent, style = MaterialTheme.typography.titleMedium)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(4) { i ->
            Box(Modifier.size(12.dp).clip(CircleShape)
                .background(if (i < Pomodoro.done % 4) colors.primary else colors.surfaceContainerHigh))
        }
    }
    Controls(
        running,
        { if (running) Pomodoro.pause(context) else Pomodoro.start(context) },
        { Pomodoro.set(context, Pomodoro.phase) },
        { Pomodoro.advance(context) },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LumenChip("25 / 5", !Pomodoro.long, { Pomodoro.set(context, Phase.FOCUS, false) })
        LumenChip("50 / 10", Pomodoro.long, { Pomodoro.set(context, Phase.FOCUS, true) })
    }
    Text("Focus sessions completed: " + Pomodoro.done, color = colors.onSurfaceVariant)
}

@Composable
private fun TimerMode(context: Context, now: Long) {
    val running = CountdownTimer.endAt > 0L
    val left = remaining(CountdownTimer.endAt, CountdownTimer.left, now)
    val accent = MaterialTheme.colorScheme.primary

    Dial(left.toFloat() / CountdownTimer.total, accent) {
        Digits(clockText(left))
        Text("${CountdownTimer.total / 60_000} min", color = accent, style = MaterialTheme.typography.titleMedium)
    }
    Controls(
        running,
        { if (running) CountdownTimer.pause(context) else CountdownTimer.start(context) },
        { CountdownTimer.set(context) },
    )
    // Changing the length restarts a running timer, so these are off while it counts.
    if (!running) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LumenChip("- 1 min", false, { CountdownTimer.set(context, CountdownTimer.total - 60_000L) })
            LumenChip("+ 1 min", false, { CountdownTimer.set(context, CountdownTimer.total + 60_000L) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(5, 10, 15, 30, 60).forEach { m ->
                LumenChip("$m", CountdownTimer.total == m * 60_000L, { CountdownTimer.set(context, m * 60_000L) })
            }
        }
    }
}

@Composable
private fun ClockMode(context: Context, now: Long) {
    val accent = MaterialTheme.colorScheme.primary
    val date = Date(now)
    val is24 = DateFormat.is24HourFormat(context)
    Dial((now / 1000 % 60 + 1) / 60f, accent) {
        Digits(DateFormat.format(if (is24) "HH:mm" else "h:mm", date).toString(), 72)
        if (!is24) Text(DateFormat.format("a", date).toString(), style = MaterialTheme.typography.titleMedium)
        Text(DateFormat.format("EEEE, d MMMM", date).toString(), color = accent,
            style = MaterialTheme.typography.titleMedium)
    }
}
