package com.example.timer

import android.content.Context
import android.content.SharedPreferences
import android.text.format.DateFormat
import androidx.compose.runtime.*

/** Every Pomodoro, timer, clock and alarm setting. */
object TimerPrefs {
    private var prefs: SharedPreferences? = null
    val defaultPresets = listOf(5, 10, 15, 30, 45, 60, 90, 120, 180)

    var focusMin by mutableIntStateOf(25)
        private set
    var shortMin by mutableIntStateOf(5)
        private set
    var longMin by mutableIntStateOf(15)
        private set
    var sessions by mutableIntStateOf(4)
        private set
    var autoStart by mutableStateOf(false)
        private set
    var pauseMedia by mutableStateOf(true)
        private set

    var presets by mutableStateOf(defaultPresets)
        private set
    const val stepMin = 5
    var keepAwake by mutableStateOf(true)
        private set

    /** Whether leaving Lumen floats a running countdown. */
    var bubble by mutableStateOf(true)
        private set

    /** "System", "12 h" or "24 h". */
    var hourFormat by mutableStateOf("System")
        private set
    var seconds by mutableStateOf(true)
        private set
    var showDate by mutableStateOf(true)
        private set
    /** "Flip" or "Digits". */
    var clockStyle by mutableStateOf("Flip")
        private set
    var scene by mutableIntStateOf(0)
        private set

    /** Empty means the system alarm sound. */
    var sound by mutableStateOf("")
        private set
    var volume by mutableIntStateOf(100)
        private set
    var gradual by mutableStateOf(true)
        private set
    var vibrate by mutableStateOf(true)
        private set
    var ringSeconds by mutableIntStateOf(60)
        private set
    var snoozeMin by mutableIntStateOf(5)
        private set
    var fullScreen by mutableStateOf(true)
        private set

    fun load(c: Context) {
        val p = c.applicationContext.getSharedPreferences("lumen_time", Context.MODE_PRIVATE)
        prefs = p
        // Carry over the old 50/10 switch and scene choice.
        val wasLong = c.getSharedPreferences("lumen_pomodoro", Context.MODE_PRIVATE).getBoolean("long", false)
        focusMin = p.getInt("focus", if (wasLong) 50 else 25)
        shortMin = p.getInt("short", if (wasLong) 10 else 5)
        longMin = p.getInt("long", if (wasLong) 20 else 15)
        sessions = p.getInt("sessions", 4).coerceAtLeast(2)
        autoStart = p.getBoolean("auto_start", false)
        pauseMedia = p.getBoolean("pause_media", true)
        presets = p.getString("presets", null)?.split(",")?.mapNotNull { it.toIntOrNull() }
            ?.takeIf { it.isNotEmpty() } ?: defaultPresets
        keepAwake = p.getBoolean("keep_awake", true)
        bubble = p.getBoolean("bubble", true)
        hourFormat = p.getString("hour_format", null) ?: "System"
        seconds = p.getBoolean("seconds", true)
        showDate = p.getBoolean("date", true)
        clockStyle = p.getString("clock_style", null) ?: "Flip"
        scene = p.getInt("scene", c.getSharedPreferences("lumen_timer", Context.MODE_PRIVATE).getInt("scene", 0))
        sound = p.getString("sound", null) ?: ""
        volume = p.getInt("volume", 100)
        gradual = p.getBoolean("gradual", true)
        vibrate = p.getBoolean("vibrate", true)
        ringSeconds = p.getInt("ring", 60)
        snoozeMin = p.getInt("snooze", 5)
        fullScreen = p.getBoolean("full_screen", true)
    }

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        prefs?.edit()?.apply(block)?.apply()
    }

    fun updateLengths(focus: Int = focusMin, short: Int = shortMin, long: Int = longMin) {
        focusMin = focus.coerceIn(1, 180)
        shortMin = short.coerceIn(1, 60)
        longMin = long.coerceIn(1, 90)
        edit { putInt("focus", focusMin).putInt("short", shortMin).putInt("long", longMin) }
    }
    fun updateSessions(v: Int) { sessions = v; edit { putInt("sessions", v) } }
    fun updateAutoStart(v: Boolean) { autoStart = v; edit { putBoolean("auto_start", v) } }
    fun updatePauseMedia(v: Boolean) { pauseMedia = v; edit { putBoolean("pause_media", v) } }
    fun updatePresets(v: List<Int>) {
        presets = v.distinct().sorted().ifEmpty { defaultPresets }
        edit { putString("presets", presets.joinToString(",")) }
    }
    fun updateKeepAwake(v: Boolean) { keepAwake = v; edit { putBoolean("keep_awake", v) } }
    fun updateBubble(v: Boolean) { bubble = v; edit { putBoolean("bubble", v) } }
    fun updateHourFormat(v: String) { hourFormat = v; edit { putString("hour_format", v) } }
    fun updateSeconds(v: Boolean) { seconds = v; edit { putBoolean("seconds", v) } }
    fun updateShowDate(v: Boolean) { showDate = v; edit { putBoolean("date", v) } }
    fun updateClockStyle(v: String) { clockStyle = v; edit { putString("clock_style", v) } }
    fun updateScene(v: Int) { scene = v; edit { putInt("scene", v) } }
    fun updateSound(v: String) { sound = v; edit { putString("sound", v) } }
    fun updateVolume(v: Int) { volume = v; edit { putInt("volume", v) } }
    fun updateGradual(v: Boolean) { gradual = v; edit { putBoolean("gradual", v) } }
    fun updateVibrate(v: Boolean) { vibrate = v; edit { putBoolean("vibrate", v) } }
    fun updateRingSeconds(v: Int) { ringSeconds = v; edit { putInt("ring", v) } }
    fun updateSnooze(v: Int) { snoozeMin = v; edit { putInt("snooze", v) } }
    fun updateFullScreen(v: Boolean) { fullScreen = v; edit { putBoolean("full_screen", v) } }

    fun is24(c: Context) = when (hourFormat) {
        "12 h" -> false
        "24 h" -> true
        else -> DateFormat.is24HourFormat(c)
    }
}
