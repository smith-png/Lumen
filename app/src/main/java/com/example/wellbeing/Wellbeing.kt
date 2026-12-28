package com.example.wellbeing

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/** Daily usage totals, kept only on this device. All times are in milliseconds. */
object Wellbeing {
    const val PREFS = "lumen_wellbeing"
    private const val TICK = 5_000L
    private const val IDLE = 120_000L

    /** What the main screen is showing: "media" or "other". */
    var mainArea = "other"
        set(value) {
            if (field != value) account()
            field = value
        }

    private lateinit var app: Context
    private val handler = Handler(Looper.getMainLooper())
    private var visible = 0
    private var area = ""
    private var playing = false
    private var video = false
    private var last = 0L
    private var touched = 0L
    private var watched = 0L
    private var pausedAt = 0L

    private val tick = object : Runnable {
        override fun run() {
            account()
            if (visible > 0 || playing) handler.postDelayed(this, TICK)
        }
    }

    fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun keepDays(c: Context) = prefs(c).getInt("keep", 21)
    fun setting(c: Context, key: String) = prefs(c).getInt(key, 0)

    fun set(c: Context, key: String, value: Int) {
        prefs(c).edit().putInt(key, value).apply()
        if (key == "keep") prune(c)
    }

    fun day(c: Context, epochDay: Long = LocalDate.now().toEpochDay()) =
        JSONObject(prefs(c).getString("d$epochDay", null) ?: "{}")

    fun total(d: JSONObject) = listOf("media", "timers", "games", "other").sumOf { d.optLong(it) }

    fun streak(c: Context): Int {
        val p = prefs(c)
        val current = LocalDate.now().toEpochDay() - p.getLong("streakDay", 0L) <= 1
        return if (current) p.getInt("streak", 0) else 0
    }

    fun prune(c: Context) {
        val oldest = LocalDate.now().toEpochDay() - keepDays(c) + 1
        val p = prefs(c)
        val edit = p.edit()
        p.all.keys.filter { key ->
            key.startsWith("d") && (key.drop(1).toLongOrNull() ?: oldest) < oldest
        }.forEach { edit.remove(it) }
        edit.apply()
    }

    fun reset(c: Context) {
        val p = prefs(c)
        val edit = p.edit()
        p.all.keys.filter { it.startsWith("d") && it.drop(1).toLongOrNull() != null }.forEach { edit.remove(it) }
        edit.remove("streak").remove("streakDay").apply()
    }

    private fun add(c: Context, epochDay: Long, values: Map<String, Long>) {
        val d = day(c, epochDay)
        values.forEach { (key, value) -> d.put(key, d.optLong(key) + value) }
        prefs(c).edit().putString("d$epochDay", d.toString()).apply()
    }

    fun focusDone(c: Context, length: Long, endedAt: Long) {
        val date = java.time.Instant.ofEpochMilli(endedAt)
            .atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()
        val before = day(c, date).optLong("focus")
        add(c, date, mapOf("focus" to length, "sessions" to 1L))
        val p = prefs(c)
        val lastDay = p.getLong("streakDay", 0L)
        if (date > lastDay) {
            val next = if (date - lastDay == 1L) p.getInt("streak", 0) + 1 else 1
            p.edit().putInt("streak", next).putLong("streakDay", date).apply()
        }
        val goal = setting(c, "focusGoal") * 60_000L
        if (goal > 0 && before < goal && before + length >= goal) say(c, "Focus goal reached!")
        prune(c)
    }

    fun touched() {
        account()
        touched = SystemClock.elapsedRealtime()
    }

    fun playback(isPlaying: Boolean, isVideo: Boolean) {
        account()
        val now = SystemClock.elapsedRealtime()
        if (playing && !isPlaying) {
            pausedAt = now
            touched = now
        }
        // A pause of five minutes or more counts as a break.
        if (!playing && isPlaying && now - pausedAt > 300_000L) watched = 0L
        playing = isPlaying
        video = isVideo
        schedule()
    }

    private fun schedule() {
        handler.removeCallbacks(tick)
        if (visible > 0 || playing) handler.postDelayed(tick, TICK)
    }

    /** Adds the time since the last call to whatever was going on during it. */
    private fun account() {
        if (!::app.isInitialized) return
        val now = SystemClock.elapsedRealtime()
        val span = (now - last).coerceIn(0L, TICK * 3)
        val running = last != 0L && (visible > 0 || playing)
        last = now
        if (!running || span == 0L) return

        val values = mutableMapOf<String, Long>()
        if (playing) values[if (video) "video" else "music"] = span
        val bucket = if (area == "main") mainArea else area
        val idle = area == "main" && mainArea != "games" && mainArea != "timers" && !playing && now - touched > IDLE
        if (visible > 0 && !idle) {
            values[bucket] = span
            val hour = LocalTime.now().hour
            if (hour >= 23 || hour < 5) values["late"] = span
        } else if (visible == 0 && playing) {
            values["bg"] = span
        }
        if (values.isEmpty()) return
        val today = LocalDate.now().toEpochDay()
        add(app, today, values)
        remind(span, today)
    }

    private fun remind(span: Long, today: Long) {
        val every = setting(app, "breakEvery") * 60_000L
        if (playing && video) {
            val before = watched
            watched += span
            if (every > 0 && before / every < watched / every) say(app, "Time for a short break!")
        }
        if (visible == 0) return
        val p = prefs(app)
        val limit = setting(app, "gameLimit") * 60_000L
        if (limit > 0 && (area == "games" || (area == "main" && mainArea == "games")) && day(app).optLong("games") >= limit && p.getLong("toldGames", 0L) != today) {
            p.edit().putLong("toldGames", today).apply()
            say(app, "You’ve reached today’s game limit.")
        }
        // A night runs from 5 am to 5 am, so that a bedtime of midnight works.
        val bedtime = setting(app, "bedtime")
        val time = LocalTime.now()
        val night = if (time.hour < 5) today - 1 else today
        val since = (time.hour * 60 + time.minute + 1140) % 1440
        if (bedtime > 0 && since >= (bedtime - 5) * 60 && p.getLong("toldBed", 0L) != night) {
            p.edit().putLong("toldBed", night).apply()
            say(app, "It’s past your bedtime.")
        }
    }

    private fun say(c: Context, text: String) = Toast.makeText(c.applicationContext, text, Toast.LENGTH_LONG).show()

    fun start(application: Application) {
        app = application
        prune(application)
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                account()
                visible++
                touched = SystemClock.elapsedRealtime()
                schedule()
            }

            override fun onActivityResumed(activity: Activity) {
                account()
                area = when (activity.javaClass.simpleName) {
                    "MainActivity" -> "main"
                    "GamesActivity" -> "games"
                    "PomodoroActivity" -> "timers"
                    else -> "other"
                }
            }

            override fun onActivityStopped(activity: Activity) {
                account()
                visible = (visible - 1).coerceAtLeast(0)
                schedule()
                if (visible == 0) WellbeingWidget.update(app)
            }

            override fun onActivityCreated(activity: Activity, state: Bundle?) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }
}

fun usageTime(ms: Long): String {
    val minutes = ms / 60_000L
    return if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"
}
