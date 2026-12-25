package com.example.timer

import android.content.*
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.LumenChip
import com.example.ui.components.LumenDialog
import com.example.ui.theme.DmSansFontFamily
import com.example.ui.icons.Ph
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import kotlin.math.ceil
import kotlinx.coroutines.delay

/** Time left, rounded up. Capped at the saved value, because [now] can be slightly old right after Start. */
private fun remaining(endAt: Long, saved: Long, now: Long) =
    if (endAt > 0L) (endAt - now).coerceIn(0L, saved) else saved

private fun clockText(millis: Long): String {
    val s = (millis + 999) / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60)
    else "%02d:%02d".format(s / 60, s % 60)
}

private fun lengthLabel(millis: Long): String {
    val s = millis / 1000
    return listOfNotNull(
        (s / 3600).takeIf { it > 0 }?.let { "$it h" },
        (s / 60 % 60).takeIf { it > 0 }?.let { "$it min" },
        (s % 60).takeIf { it > 0 }?.let { "$it s" },
    ).joinToString(" ")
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
    val prefs = remember { context.getSharedPreferences("lumen_timer", Context.MODE_PRIVATE) }
    var scene by remember { mutableStateOf(Scene.entries.getOrElse(prefs.getInt("scene", 0)) { Scene.OFF }) }
    var immersive by rememberSaveable { mutableStateOf(false) }
    BackHandler(immersive) { immersive = false }
    val shown = if (immersive && scene == Scene.OFF) Scene.DAWN else scene
    // Timer stays awake while counting; Clock and immersive view stay awake while open.
    val view = LocalView.current
    val awake = immersive || mode == 2 || (mode == 1 && CountdownTimer.endAt > 0L)
    DisposableEffect(view, awake) {
        view.keepScreenOn = awake
        onDispose { view.keepScreenOn = false }
    }

    val titles = listOf("Pomodoro", "Timer", "Clock")
    val sceneRow: @Composable () -> Unit = {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LumenChip("Immersive", false, { immersive = true })
            Scene.entries.forEach { s ->
                LumenChip(s.label, scene == s, {
                    scene = s
                    prefs.edit().putInt("scene", s.ordinal).apply()
                })
            }
        }
    }

    SceneTheme(shown) {
    if (shown != Scene.OFF) {
        val progress = when (mode) {
            0 -> 1f - remaining(Pomodoro.endAt, Pomodoro.left, now).toFloat() / Pomodoro.total()
            1 -> 1f - remaining(CountdownTimer.endAt, CountdownTimer.left, now).toFloat() / CountdownTimer.total
            else -> Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalTime().toSecondOfDay() / 86400f
        }
        SceneBackground(shown, progress, Modifier.fillMaxSize())
    }
    if (immersive) ImmersiveView(context, mode, now) { immersive = false }
    else BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding()) {
        val wide = maxWidth >= 720.dp
        val tabs: @Composable () -> Unit = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                titles.forEachIndexed { i, label -> LumenChip(label, mode == i, { mode = i }) }
            }
        }
        val header: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(Ph.X, "Close") }
                Text(titles[mode], style = MaterialTheme.typography.titleLarge)
                if (wide) {
                    Spacer(Modifier.weight(1f))
                    tabs()
                }
            }
        }
        if (wide) {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                header()
                sceneRow()
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        val dial = minOf(maxWidth, maxHeight, 560.dp)
                        when (mode) {
                            0 -> PomodoroDial(now, dial)
                            1 -> TimerDial(context, now, dial)
                            else -> FlipClock(context, now)
                        }
                    }
                    Surface(
                        Modifier.width(380.dp).fillMaxHeight(),
                        shape = RoundedCornerShape(32.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        BoxWithConstraints {
                            Column(
                                Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight)
                                    .fillMaxWidth().padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
                            ) {
                                when (mode) {
                                    0 -> PomodoroPanel(context, now)
                                    1 -> TimerPanel(context)
                                    else -> CalendarCard(today(now))
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                header()
                tabs()
                sceneRow()
                when (mode) {
                    0 -> { PomodoroDial(now, 340.dp); PomodoroPanel(context, now) }
                    1 -> { TimerDial(context, now, 340.dp); TimerPanel(context) }
                    else -> { FlipClock(context, now); CalendarCard(today(now), Modifier.widthIn(max = 420.dp)) }
                }
            }
        }
    }
    }
}

/** Big plain digits over the scene. Tap to show or hide the buttons. */
@Composable
private fun ImmersiveView(context: Context, mode: Int, now: Long, onExit: () -> Unit) {
    var controls by rememberSaveable { mutableStateOf(true) }
    val running = if (mode == 0) Pomodoro.endAt > 0L else CountdownTimer.endAt > 0L
    val text = when (mode) {
        0 -> clockText(remaining(Pomodoro.endAt, Pomodoro.left, now))
        1 -> clockText(remaining(CountdownTimer.endAt, CountdownTimer.left, now))
        else -> DateFormat.format(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm", Date(now)).toString()
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().clickable { controls = !controls }.systemBarsPadding().padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        val size = with(LocalDensity.current) { (maxWidth * if (text.length > 5) 0.18f else 0.26f).coerceAtMost(220.dp).toSp() }
        Text(text, fontFamily = FontFamily.Serif, fontSize = size, maxLines = 1, softWrap = false)
        if (controls) {
            Row(
                Modifier.align(Alignment.BottomCenter),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (mode != 2) LumenChip(if (running) "Pause" else "Start", false, {
                    if (mode == 0) { if (running) Pomodoro.pause(context) else Pomodoro.start(context) }
                    else { if (running) CountdownTimer.pause(context) else CountdownTimer.start(context) }
                })
                LumenChip("Exit immersive", false, onExit)
            }
        }
    }
}

private fun today(now: Long) = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()

/** Sixty ticks around the digits; the lit ones show how much is left. */
@Composable
private fun Dial(fraction: Float, accent: Color, size: Dp, content: @Composable ColumnScope.() -> Unit) {
    val track = MaterialTheme.colorScheme.outlineVariant
    Box(
        Modifier.sizeIn(maxWidth = size, maxHeight = size).fillMaxWidth().aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val lit = ceil(60 * fraction.coerceIn(0f, 1f)).toInt()
            repeat(60) { i ->
                val length = this.size.width * if (i % 5 == 0) 0.055f else 0.03f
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
private fun Digits(text: String, dial: Dp) {
    // Sized from the dial, so tablets get big digits; hours need a smaller size to fit.
    val size = with(LocalDensity.current) { (dial * if (text.length > 5) 0.15f else 0.21f).toSp() }
    Text(
        text,
        fontFamily = DmSansFontFamily,
        fontSize = size,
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
private fun phaseAccent() =
    if (Pomodoro.phase == Phase.FOCUS) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary

@Composable
private fun PomodoroDial(now: Long, size: Dp) {
    val left = remaining(Pomodoro.endAt, Pomodoro.left, now)
    val accent = phaseAccent()
    Dial(left.toFloat() / Pomodoro.total(), accent, size) {
        Digits(clockText(left), size)
        Text(Pomodoro.phase.label, color = accent, style = MaterialTheme.typography.titleMedium)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PomodoroPanel(context: Context, now: Long) {
    val colors = MaterialTheme.colorScheme
    val running = Pomodoro.endAt > 0L

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        Phase.values().forEach { p ->
            LumenChip(p.label, Pomodoro.phase == p, { Pomodoro.set(context, p) })
        }
    }
    // All four stay lit through the long break they earned.
    val lit = if (Pomodoro.phase == Phase.LONG && Pomodoro.done > 0 && Pomodoro.done % 4 == 0) 4 else Pomodoro.done % 4
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(4) { i ->
            Box(Modifier.size(12.dp).clip(CircleShape)
                .background(if (i < lit) colors.primary else colors.surfaceContainerHighest))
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
private fun TimerDial(context: Context, now: Long, size: Dp) {
    val running = CountdownTimer.endAt > 0L
    val left = remaining(CountdownTimer.endAt, CountdownTimer.left, now)
    val accent = MaterialTheme.colorScheme.primary
    var editing by rememberSaveable { mutableStateOf(false) }

    Dial(left.toFloat() / CountdownTimer.total, accent, size) {
        Box(Modifier.clickable(enabled = !running, onClickLabel = "Set time") { editing = true }) {
            Digits(clockText(left), size)
        }
        Text(lengthLabel(CountdownTimer.total), color = accent, style = MaterialTheme.typography.titleMedium)
    }
    if (editing) TimeEntry(context) { editing = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimerPanel(context: Context) {
    val running = CountdownTimer.endAt > 0L
    var editing by rememberSaveable { mutableStateOf(false) }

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
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(5, 10, 15, 30, 45, 60, 90, 120, 180).forEach { m ->
                LumenChip(lengthLabel(m * 60_000L), CountdownTimer.total == m * 60_000L,
                    { CountdownTimer.set(context, m * 60_000L) })
            }
        }
        LumenChip("Set time", false, { editing = true }, icon = Ph.PencilSimple)
    }
    if (editing) TimeEntry(context) { editing = false }
}

/** Typed hours, minutes and seconds. */
@Composable
private fun TimeEntry(context: Context, onDismiss: () -> Unit) {
    val start = CountdownTimer.total / 1000
    var h by rememberSaveable { mutableStateOf((start / 3600).toString()) }
    var m by rememberSaveable { mutableStateOf((start / 60 % 60).toString()) }
    var sec by rememberSaveable { mutableStateOf((start % 60).toString()) }
    val millis = ((h.toLongOrNull() ?: 0L) * 3600 + (m.toLongOrNull() ?: 0L) * 60 + (sec.toLongOrNull() ?: 0L)) * 1000

    LumenDialog(
        title = "Set time",
        confirmLabel = "Set",
        onConfirm = { CountdownTimer.set(context, millis); onDismiss() },
        onDismiss = onDismiss,
        confirmEnabled = millis > 0,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeField("Hours", h, Modifier.weight(1f)) { h = it }
            TimeField("Minutes", m, Modifier.weight(1f)) { m = it }
            TimeField("Seconds", sec, Modifier.weight(1f)) { sec = it }
        }
    }
}

@Composable
private fun TimeField(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value,
        { text -> onChange(text.filter { it.isDigit() }.take(2)) },
        modifier.onFocusChanged { if (it.isFocused && value == "0") onChange("") },
        label = { Text(label, maxLines = 1) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@Composable
private fun FlipClock(context: Context, now: Long) {
    val date = Date(now)
    val is24 = DateFormat.is24HourFormat(context)
    val parts = listOf(if (is24) "HH" else "hh", "mm", "ss").map { DateFormat.format(it, date).toString() }

    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val card = minOf((maxWidth - 24.dp) / 3, 210.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                parts.forEach { FlipCard(it, card) }
            }
            val pattern = if (is24) "EEEE, d MMMM" else "a  ·  EEEE, d MMMM"
            Text(DateFormat.format(pattern, date).toString(), color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleLarge)
        }
    }
}
