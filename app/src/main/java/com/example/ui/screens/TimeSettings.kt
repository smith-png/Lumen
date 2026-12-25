package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.example.timer.*

/** Changes a length, and resets a stopped Pomodoro so the dial shows it at once. */
@Composable
private fun LengthRow(title: String, options: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    val context = LocalContext.current.applicationContext
    ChoiceRow(title, (options + selected).distinct().sorted(), selected, {
        Pomodoro.load(context)
        onSelect(it)
        if (Pomodoro.endAt == 0L) Pomodoro.set(context, Pomodoro.phase)
    })
}

@Composable
internal fun PomodoroSection() {
    LengthRow("Focus (minutes)", listOf(15, 20, 25, 30, 45, 50, 60, 90), TimerPrefs.focusMin) {
        TimerPrefs.updateLengths(focus = it)
    }
    LengthRow("Short break (minutes)", listOf(3, 5, 10, 15), TimerPrefs.shortMin) {
        TimerPrefs.updateLengths(short = it)
    }
    LengthRow("Long break (minutes)", listOf(10, 15, 20, 30), TimerPrefs.longMin) {
        TimerPrefs.updateLengths(long = it)
    }
    ChoiceRow("Focus sessions before a long break", listOf(2, 3, 4, 5, 6), TimerPrefs.sessions,
        TimerPrefs::updateSessions)
    SwitchRow("Auto-start next phase", "The next countdown begins while the alarm rings",
        TimerPrefs.autoStart, TimerPrefs::updateAutoStart)
    SwitchRow("Pause media when focus ends", "Stops your video or music for the break",
        TimerPrefs.pauseMedia, TimerPrefs::updatePauseMedia)
}

@Composable
internal fun TimerSection() {
    var minutes by remember { mutableIntStateOf(20) }
    ChoiceRow("Add and subtract step (minutes)", listOf(1, 5, 10), TimerPrefs.stepMin, TimerPrefs::updateStep)
    SwitchRow("Keep screen on", "While the timer is counting", TimerPrefs.keepAwake, TimerPrefs::updateKeepAwake)
    ChoiceRow("Presets (tap one to remove it)", TimerPrefs.presets, null, {
        TimerPrefs.updatePresets(TimerPrefs.presets - (it ?: 0))
    })
    ChoiceRow("New preset (minutes)", listOf(1, 3, 20, 25, 40, 50, 75, 150), minutes, { minutes = it })
    ActionRow("Add $minutes min preset") { TimerPrefs.updatePresets(TimerPrefs.presets + minutes) }
    ActionRow("Restore default presets") { TimerPrefs.updatePresets(TimerPrefs.defaultPresets) }
}

@Composable
internal fun ClockSection() {
    ChoiceRow("Hour format", listOf("System", "12 h", "24 h"), TimerPrefs.hourFormat, TimerPrefs::updateHourFormat,
        detail = "The home screen widget follows the tablet's own setting")
    ChoiceRow("Style", listOf("Flip", "Digits"), TimerPrefs.clockStyle, TimerPrefs::updateClockStyle)
    SwitchRow("Show seconds", "On the Clock tab", TimerPrefs.seconds, TimerPrefs::updateSeconds)
    SwitchRow("Show date", "Under the clock", TimerPrefs.showDate, TimerPrefs::updateShowDate)
    val scenes = listOf("Off", "Dawn hills", "Desert dusk")
    ChoiceRow("Scene for timers and alarm", scenes, scenes.getOrElse(TimerPrefs.scene) { "Off" }, {
        TimerPrefs.updateScene(scenes.indexOf(it))
    })
}

@Composable
internal fun AlarmSection() {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = if (Build.VERSION.SDK_INT >= 33) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            TimerPrefs.updateSound(uri?.toString() ?: "")
        }
    }
    val name = remember(TimerPrefs.sound) {
        TimerPrefs.sound.takeIf { it.isNotEmpty() }?.let {
            runCatching { RingtoneManager.getRingtone(context, Uri.parse(it))?.getTitle(context) }.getOrNull()
        } ?: "System alarm"
    }
    ActionRow("Sound: $name") {
        picker.launch(
            Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                .putExtra(
                    RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                    TimerPrefs.sound.takeIf { it.isNotEmpty() }?.let(Uri::parse),
                ),
        )
    }
    ChoiceRow("Volume (% of alarm volume)", listOf(25, 50, 75, 100), TimerPrefs.volume, TimerPrefs::updateVolume)
    SwitchRow("Rise gradually", "Gets louder over 15 seconds", TimerPrefs.gradual, TimerPrefs::updateGradual)
    SwitchRow("Vibrate", "If the device can", TimerPrefs.vibrate, TimerPrefs::updateVibrate)
    ChoiceRow("Ring for (seconds)", listOf(30, 60, 120, 300), TimerPrefs.ringSeconds, TimerPrefs::updateRingSeconds)
    ChoiceRow("Snooze (minutes)", listOf(1, 3, 5, 10), TimerPrefs.snoozeMin, TimerPrefs::updateSnooze)
    SwitchRow("Full-screen Time's Up", "Over the lock screen or inside Lumen",
        TimerPrefs.fullScreen, TimerPrefs::updateFullScreen)
    ActionRow("Test alarm") { TimerAlarms.ring(context.applicationContext, KIND_TEST, "Test alarm") }
}
