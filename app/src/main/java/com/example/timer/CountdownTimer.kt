package com.example.timer

import android.content.*
import androidx.compose.runtime.*

/** The plain countdown timer, saved like the Pomodoro one. */
object CountdownTimer {
    private const val ALARM_ID = 9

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

    fun start(c: Context) {
        TimerAlarms.silence(c)
        endAt = System.currentTimeMillis() + left
        TimerAlarms.schedule(c, ALARM_ID, endAt)
        save(c)
    }

    fun pause(c: Context) {
        left = (endAt - System.currentTimeMillis()).coerceIn(0L, left)
        TimerAlarms.cancel(c, ALARM_ID)
        endAt = 0L
        save(c)
    }

    /** Stops the timer and sets a new length, between 1 second and 99:59:59. */
    fun set(c: Context, length: Long = total) {
        TimerAlarms.cancel(c, ALARM_ID)
        endAt = 0L
        total = length.coerceIn(1_000L, 359_999_000L)
        left = total
        prefs(c).edit().remove("restore").apply()
        save(c)
    }

    /** Rings again shortly, then returns to the length that was set before. */
    fun snooze(c: Context) {
        val keep = prefs(c).getLong("restore", 0L).takeIf { it > 0L } ?: total
        set(c, TimerPrefs.snoozeMin * 60_000L)
        start(c)
        prefs(c).edit().putLong("restore", keep).apply()
    }

    /** Puts the alarm back after a restart. */
    fun restore(c: Context) {
        if (endAt > System.currentTimeMillis()) TimerAlarms.schedule(c, ALARM_ID, endAt)
    }

    fun finishIfDue(c: Context) {
        if (endAt == 0L || System.currentTimeMillis() < endAt - 500L) return
        set(c, prefs(c).getLong("restore", 0L).takeIf { it > 0L } ?: total)
        TimerAlarms.ring(c, KIND_TIMER, "Timer finished")
    }
}
