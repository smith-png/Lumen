package com.example.timer

import android.content.*
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.LumenChip
import com.example.ui.icons.Ph
import java.util.Date
import kotlin.math.ceil
import kotlinx.coroutines.delay

private val TimeFont = FontFamily(Font(R.font.syne_regular, FontWeight.Normal))

/** Time left, rounded up. Capped at the saved value, because [now] can be slightly old right after Start. */
private fun remaining(endAt: Long, saved: Long, now: Long) =
    if (endAt > 0L) (endAt - now).coerceIn(0L, saved) else saved

private fun clockText(millis: Long): String {
    val s = (millis + 999) / 1000
    return "%02d:%02d".format(s / 60, s % 60)
}

@Composable
internal fun TimeScreen(start: Int, onBack: () -> Unit) {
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
