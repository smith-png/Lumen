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

    fun start(c: Context) {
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
        TimerAlarms.notify(
            c, ALARM_ID, "pomodoro", "Pomodoro",
            title = if (wasFocus) "Focus done" else "Break over",
            text = "Next: " + phase.label,
        )
    }
}
