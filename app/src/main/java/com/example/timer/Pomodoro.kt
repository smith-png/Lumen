package com.example.timer

import android.content.*
import androidx.compose.runtime.*
import com.example.playback.PlayerTools

enum class Phase(val label: String) { FOCUS("Focus"), SHORT("Short break"), LONG("Long break") }

/** Timer state, saved so it survives the app being closed. */
object Pomodoro {
    private const val ALARM_ID = 7

    var phase by mutableStateOf(Phase.FOCUS)
    var endAt by mutableStateOf(0L) // 0 while stopped
    var left by mutableStateOf(25 * 60_000L)
    var done by mutableStateOf(0)

    fun total(p: Phase = phase): Long = 60_000L * when (p) {
        Phase.FOCUS -> TimerPrefs.focusMin
        Phase.SHORT -> TimerPrefs.shortMin
        Phase.LONG -> TimerPrefs.longMin
    }

    private fun prefs(c: Context) = c.getSharedPreferences("lumen_pomodoro", Context.MODE_PRIVATE)

    fun load(c: Context) {
        val p = prefs(c)
        phase = Phase.values()[p.getInt("phase", 0)]
        endAt = p.getLong("end", 0L)
        left = p.getLong("left", total())
        done = p.getInt("done", 0)
    }

    private fun save(c: Context) = prefs(c).edit().putInt("phase", phase.ordinal)
        .putLong("end", endAt).putLong("left", left).putInt("done", done).apply()

    fun start(c: Context, silence: Boolean = true) {
        if (silence) TimerAlarms.silence(c)
        endAt = System.currentTimeMillis() + left
        TimerAlarms.schedule(c, ALARM_ID, endAt)
        save(c)
    }

    private fun stop(c: Context) {
        TimerAlarms.cancel(c, ALARM_ID)
        endAt = 0L
    }

    fun pause(c: Context) {
        left = (endAt - System.currentTimeMillis()).coerceAtLeast(0L)
        stop(c)
        save(c)
    }

    fun set(c: Context, next: Phase) {
        stop(c)
        phase = next
        left = total(next)
        save(c)
    }

    /** Moves to the next phase. A full set of focus sessions earns the long break. */
    fun advance(c: Context) {
        if (phase == Phase.FOCUS) {
            done++
            set(c, if (done % TimerPrefs.sessions == 0) Phase.LONG else Phase.SHORT)
        } else {
            set(c, Phase.FOCUS)
        }
    }

    /** Puts the alarm back after a restart. */
    fun restore(c: Context) {
        if (endAt > System.currentTimeMillis()) TimerAlarms.schedule(c, ALARM_ID, endAt)
    }

    fun finishIfDue(c: Context) {
        if (endAt == 0L || System.currentTimeMillis() < endAt - 500L) return
        val wasFocus = phase == Phase.FOCUS
        if (wasFocus) com.example.wellbeing.Wellbeing.focusDone(c, total(Phase.FOCUS), endAt)
        AlarmState.ended = clockOf(total(phase))
        advance(c)
        if (wasFocus && TimerPrefs.pauseMedia) PlayerTools.pauseRequest = true
        if (TimerPrefs.autoStart) start(c, silence = false)
        val done = if (wasFocus) "Focus done" else "Break over"
        TimerAlarms.ring(c, KIND_POMODORO, done + ". Next: " + phase.label)
    }
}

internal fun clockOf(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
}
