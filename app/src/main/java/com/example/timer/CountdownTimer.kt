package com.example.timer

import android.content.*
import androidx.compose.runtime.*

/** The plain countdown timer, saved like the Pomodoro one. */
object CountdownTimer {
    private const val ALARM_ID = 9

    var endAt by mutableStateOf(0L) // 0 while stopped
    var left by mutableStateOf(5 * 60_000L)
    var total by mutableStateOf(5 * 60_000L)

    /** The saved sequence being run, its steps in milliseconds and which one is up. */
    var sequence by mutableStateOf("")
        private set
    var steps by mutableStateOf(listOf<Long>())
        private set
    var step by mutableStateOf(0)
        private set

    /** True for a moment after finishing, so the page stays at zero while the alarm screen arrives. */
    var held by mutableStateOf(false)

    private fun prefs(c: Context) = c.getSharedPreferences("lumen_timer", Context.MODE_PRIVATE)

    fun load(c: Context) {
        val p = prefs(c)
        total = p.getLong("total", 5 * 60_000L)
        left = p.getLong("left", total)
        endAt = p.getLong("end", 0L)
        sequence = p.getString("sequence", "").orEmpty()
        steps = p.getString("steps", "").orEmpty().split(",").mapNotNull { it.toLongOrNull() }
        step = p.getInt("step", 0)
    }

    private fun save(c: Context) =
        prefs(c).edit().putLong("total", total).putLong("left", left).putLong("end", endAt)
            .putString("sequence", sequence).putString("steps", steps.joinToString(",")).putInt("step", step).apply()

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

    /** Readies a saved sequence at its first step. */
    fun load(c: Context, preset: TimerSequence) {
        set(c, preset.steps[0] * 60_000L)
        sequence = preset.name
        steps = preset.steps.map { it * 60_000L }
        save(c)
    }

    /** Stops the timer and sets a new length, between 1 second and 99:59:59. */
    fun set(c: Context, length: Long = total) {
        TimerAlarms.cancel(c, ALARM_ID)
        endAt = 0L
        sequence = ""
        steps = emptyList()
        step = 0
        total = length.coerceIn(1_000L, 359_999_000L)
        left = total
        prefs(c).edit().remove("restore").apply()
        save(c)
    }

    /** Rings again shortly, then returns to the length that was set before. */
    fun snooze(c: Context) {
        // The next step of a sequence is already counting, so there is nothing to put off.
        if (steps.isNotEmpty() && endAt > 0L) {
            TimerAlarms.silence(c)
            return
        }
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
        if (step + 1 < steps.size) {
            step++
            total = steps[step]
            left = total
            endAt = System.currentTimeMillis() + left
            TimerAlarms.schedule(c, ALARM_ID, endAt)
            save(c)
            AlarmState.ended = clockOf(steps[step - 1])
            TimerAlarms.ring(c, KIND_TIMER, "Step $step done. Next: ${lengthOf(total)}")
            return
        }
        // A finished sequence goes back to its start, ready to run again.
        AlarmState.ended = clockOf(if (steps.size > 1) steps.sum() else total)
        if (steps.size > 1) {
            load(c, TimerSequence(sequence, steps.map { (it / 60_000L).toInt() }))
            TimerAlarms.ring(c, KIND_TIMER, "$sequence finished")
            return
        }
        held = true
        set(c, prefs(c).getLong("restore", 0L).takeIf { it > 0L } ?: total)
        TimerAlarms.ring(c, KIND_TIMER, "Timer finished")
    }

    private fun lengthOf(millis: Long) = "${millis / 60_000L} min"
}
