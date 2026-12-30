package com.example.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.timer.*
import com.example.ui.components.LumenChip
import com.example.ui.components.LumenDialog

/** Saves new lengths, and resets a stopped Pomodoro so the dial shows them at once. */
private fun setLengths(
    context: Context,
    focus: Int = TimerPrefs.focusMin,
    short: Int = TimerPrefs.shortMin,
    long: Int = TimerPrefs.longMin,
) {
    Pomodoro.load(context)
    TimerPrefs.updateLengths(focus, short, long)
    if (Pomodoro.endAt == 0L) Pomodoro.set(context, Pomodoro.phase)
}

/** One number with minus and plus buttons. */
@Composable
private fun StepperRow(title: String, value: Int, range: IntRange, step: Int, onChange: (Int) -> Unit) {
    SettingsCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            FilledTonalIconButton(
                { onChange((value - step).coerceIn(range)) },
                enabled = value > range.first,
            ) { Text("\u2212", style = MaterialTheme.typography.titleLarge) }
            Text("$value", Modifier.width(64.dp), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleLarge)
            FilledTonalIconButton(
                { onChange((value + step).coerceIn(range)) },
                enabled = value < range.last,
            ) { Text("+", style = MaterialTheme.typography.titleLarge) }
        }
    }
}

@Composable
internal fun PomodoroSection() {
    val context = LocalContext.current.applicationContext
    var custom by rememberSaveable { mutableStateOf(false) }
    val lengths = Triple(TimerPrefs.focusMin, TimerPrefs.shortMin, TimerPrefs.longMin)
    val presets = mapOf("25 / 5" to Triple(25, 5, 15), "50 / 10" to Triple(50, 10, 20))
    val match = presets.entries.firstOrNull { it.value == lengths }?.key
    val selected = if (custom || match == null) "Custom" else match

    ChoiceRow("Focus / break (minutes)", presets.keys.toList() + "Custom", selected, { choice ->
        val preset = presets[choice]
        custom = preset == null
        if (preset != null) setLengths(context, preset.first, preset.second, preset.third)
    })
    AnimatedVisibility(selected == "Custom") {
        Column {
            StepperRow("Focus (minutes)", TimerPrefs.focusMin, 5..180, 5) {
                custom = true // stays open even if the numbers land on a preset
                setLengths(context, focus = it)
            }
            StepperRow("Short break (minutes)", TimerPrefs.shortMin, 1..60, 1) {
                custom = true
                setLengths(context, short = it)
            }
            StepperRow("Long break (minutes)", TimerPrefs.longMin, 5..90, 5) {
                custom = true
                setLengths(context, long = it)
            }
            StepperRow("Sessions before a long break", TimerPrefs.sessions, 2..8, 1) {
                custom = true
                TimerPrefs.updateSessions(it)
            }
        }
    }
    SwitchRow("Auto-start next phase", "The next countdown begins while the alarm rings",
        TimerPrefs.autoStart, TimerPrefs::updateAutoStart)
    SwitchRow("Pause media when focus ends", "Stops your video or music for the break",
        TimerPrefs.pauseMedia, TimerPrefs::updatePauseMedia)
    BubbleRow()
}

/** One setting shared by the Pomodoro and timer pages. */
@Composable
private fun BubbleRow() {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(TimerBubbleService.allowed(context)) }
    // Checked again on return from Android's permission page.
    LaunchedEffect(Unit) {
        while (true) {
            allowed = TimerBubbleService.allowed(context)
            kotlinx.coroutines.delay(1_000L)
        }
    }
    SwitchRow(
        "Floating timer",
        if (TimerPrefs.bubble && !allowed) "Allow \"display over other apps\" to use it"
        else "A small bubble when you leave Lumen with a countdown running",
        TimerPrefs.bubble && allowed,
    ) { on ->
        TimerPrefs.updateBubble(on)
        if (on && !allowed) TimerBubbleService.askPermission(context)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimerSection() {
    var editing by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    SettingsCard {
        Text("Presets", style = MaterialTheme.typography.titleMedium)
        if (editing) {
            Text("Tap a preset to remove it", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(
            Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TimerPrefs.presets.forEach { m ->
                LumenChip(if (editing) "$m min  \u2715" else "$m min", false, {
                    if (editing) TimerPrefs.updatePresets(TimerPrefs.presets - m)
                })
            }
            LumenChip("+ Add", false, { adding = true })
            LumenChip(if (editing) "Done" else "Edit", editing, { editing = !editing })
        }
    }
    SwitchRow("Keep screen on", "While the timer is counting", TimerPrefs.keepAwake, TimerPrefs::updateKeepAwake)
    ActionRow("Reset presets") { TimerPrefs.updatePresets(TimerPrefs.defaultPresets) }
    BubbleRow()

    if (adding) {
        var text by rememberSaveable { mutableStateOf("") }
        val minutes = text.toIntOrNull() ?: 0
        LumenDialog(
            title = "New preset",
            confirmLabel = "Add",
            onConfirm = { TimerPrefs.updatePresets(TimerPrefs.presets + minutes); adding = false },
            onDismiss = { adding = false },
            confirmEnabled = minutes > 0,
        ) {
            OutlinedTextField(
                text,
                { value -> text = value.filter { it.isDigit() }.take(3) },
                label = { Text("Minutes") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
    }
}

@Composable
internal fun ClockSection() {
    ChoiceRow("Hour format", listOf("System", "12 h", "24 h"), TimerPrefs.hourFormat, TimerPrefs::updateHourFormat,
        detail = "The home screen widget follows the tablet's own setting")
    ChoiceRow("Style", listOf("Flip", "Digits"), TimerPrefs.clockStyle, TimerPrefs::updateClockStyle)
    SwitchRow("Show seconds", "On the Clock tab", TimerPrefs.seconds, TimerPrefs::updateSeconds)
    SwitchRow("Show date", "Under the clock", TimerPrefs.showDate, TimerPrefs::updateShowDate)
    val scenes = com.example.timer.Scene.entries.map { it.label }
    ChoiceRow("Scene for timers and alarm", scenes, scenes.getOrElse(TimerPrefs.scene) { "None" }, {
        TimerPrefs.updateScene(scenes.indexOf(it))
    })
}

@Composable
internal fun AlarmSection() {
    val context = LocalContext.current
    val pickRingtone = rememberRingtonePicker(TimerPrefs.sound, TimerPrefs::updateSound)
    val pickFile = rememberAudioFilePicker(TimerPrefs::updateSound)
    val name = remember(TimerPrefs.sound) {
        if (TimerPrefs.sound.isEmpty()) "System alarm" else soundName(context, TimerPrefs.sound)
    }
    ActionRow("Sound: $name", pickRingtone)
    ActionRow("Choose audio file", pickFile)
    ChoiceRow("Volume (% of alarm volume)", listOf(25, 50, 75, 100), TimerPrefs.volume, TimerPrefs::updateVolume)
    SwitchRow("Rise gradually", "Gets louder over 15 seconds", TimerPrefs.gradual, TimerPrefs::updateGradual)
    SwitchRow("Vibrate", "If the device can", TimerPrefs.vibrate, TimerPrefs::updateVibrate)
    ChoiceRow("Ring for (seconds)", listOf(30, 60, 120, 300), TimerPrefs.ringSeconds, TimerPrefs::updateRingSeconds)
    ChoiceRow("Snooze (minutes)", listOf(1, 3, 5, 10), TimerPrefs.snoozeMin, TimerPrefs::updateSnooze)
    SwitchRow("Full-screen Time's Up", "Over the lock screen or inside Lumen",
        TimerPrefs.fullScreen, TimerPrefs::updateFullScreen)
    ActionRow("Test alarm") { TimerAlarms.ring(context.applicationContext, KIND_TEST, "Test alarm") }
}
