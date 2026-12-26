package com.example.timer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.*
import java.time.Instant
import java.time.ZoneId
import org.json.JSONArray
import org.json.JSONObject

/** [days] has bit 0 for Monday to bit 6 for Sunday; 0 rings once. An empty [sound] uses the default. */
internal data class Alarm(
    val id: Int = 0,
    val hour: Int = 7,
    val minute: Int = 0,
    val days: Int = 0,
    val label: String = "",
    val sound: String = "",
    val on: Boolean = true,
    val at: Long = 0L,
    val snoozeAt: Long = 0L,
)

internal const val ACTION_ALARM = "lumen.alarm"
private const val MAIN_CODE = 1_000
private const val SNOOZE_CODE = 100_000

/** The saved clock alarms and their scheduling. */
internal object Alarms {
    var list by mutableStateOf(listOf<Alarm>())
        private set

    private fun prefs(c: Context) = c.getSharedPreferences("lumen_alarms", Context.MODE_PRIVATE)

    fun load(c: Context) {
        val array = runCatching { JSONArray(prefs(c).getString("list", "[]")) }.getOrDefault(JSONArray())
        list = (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            Alarm(
                o.getInt("id"), o.getInt("hour"), o.getInt("minute"), o.optInt("days"), o.optString("label"),
                o.optString("sound"), o.optBoolean("on"), o.optLong("at"), o.optLong("snoozeAt"),
            )
        }
    }

    private fun save(c: Context, next: List<Alarm>) {
        list = next.sortedBy { it.hour * 60 + it.minute }
        val array = JSONArray()
        list.forEach {
            array.put(
                JSONObject().put("id", it.id).put("hour", it.hour).put("minute", it.minute).put("days", it.days)
                    .put("label", it.label).put("sound", it.sound).put("on", it.on).put("at", it.at)
                    .put("snoozeAt", it.snoozeAt),
            )
        }
        prefs(c).edit().putString("list", array.toString()).apply()
    }

    private fun replace(c: Context, alarm: Alarm) = save(c, list.filter { it.id != alarm.id } + alarm)

    /** The first matching wall-clock time later than [after]. */
    fun nextTime(alarm: Alarm, after: Long = System.currentTimeMillis()): Long {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(after).atZone(zone).toLocalDate()
        for (offset in 0L..7L) {
            val date = today.plusDays(offset)
            val time = date.atTime(alarm.hour, alarm.minute).atZone(zone).toInstant().toEpochMilli()
            val dayMatches = alarm.days == 0 || alarm.days and (1 shl (date.dayOfWeek.value - 1)) != 0
            if (dayMatches && time > after) return time
        }
        return after + 86_400_000L
    }

    private fun pending(c: Context, id: Int, snoozed: Boolean) = PendingIntent.getBroadcast(
        c, (if (snoozed) SNOOZE_CODE else MAIN_CODE) + id,
        Intent(c, PomodoroReceiver::class.java).setAction(ACTION_ALARM)
            .putExtra("alarm", id).putExtra("snoozed", snoozed),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun schedule(c: Context, id: Int, at: Long, snoozed: Boolean) {
        val manager = c.getSystemService(AlarmManager::class.java)
        val show = PendingIntent.getActivity(
            c, 36, Intent(c, PomodoroActivity::class.java).putExtra("mode", 2),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        try {
            manager.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), pending(c, id, snoozed))
        } catch (_: SecurityException) {
            // Exact alarms were switched off in system settings; this one may ring late.
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(c, id, snoozed))
        }
    }

    private fun cancel(c: Context, id: Int) {
        val manager = c.getSystemService(AlarmManager::class.java)
        manager.cancel(pending(c, id, false))
        manager.cancel(pending(c, id, true))
    }

    fun cancelAll(c: Context) {
        load(c)
        list.forEach { cancel(c, it.id) }
    }

    /** Adds or changes an alarm; id 0 means new. Any snooze is dropped. */
    fun put(c: Context, alarm: Alarm) {
        load(c)
        val id = if (alarm.id > 0) alarm.id else (list.maxOfOrNull { it.id } ?: 0) + 1
        cancel(c, id)
        val next = alarm.copy(id = id, at = if (alarm.on) nextTime(alarm) else 0L, snoozeAt = 0L)
        if (next.on) schedule(c, id, next.at, false)
        replace(c, next)
    }

    fun remove(c: Context, id: Int) {
        load(c)
        cancel(c, id)
        save(c, list.filter { it.id != id })
    }

    fun fire(c: Context, id: Int, snoozed: Boolean) {
        load(c)
        val alarm = list.firstOrNull { it.id == id } ?: return
        if (snoozed) {
            if (alarm.snoozeAt == 0L) return
            replace(c, alarm.copy(snoozeAt = 0L))
        } else {
            if (!alarm.on) return
            if (alarm.days == 0) {
                replace(c, alarm.copy(on = false, at = 0L))
            } else {
                val at = nextTime(alarm, maxOf(System.currentTimeMillis(), alarm.at))
                schedule(c, id, at, false)
                replace(c, alarm.copy(at = at))
            }
        }
        TimerAlarms.ring(c, KIND_ALARM, alarm.label.ifEmpty { "Alarm" }, id)
    }

    fun snooze(c: Context, id: Int) {
        load(c)
        val alarm = list.firstOrNull { it.id == id } ?: return
        val at = System.currentTimeMillis() + TimerPrefs.snoozeMin * 60_000L
        schedule(c, id, at, true)
        replace(c, alarm.copy(snoozeAt = at))
    }

    /** Puts alarms back after a restart, an update or a clock change. */
    fun restore(c: Context, clockChanged: Boolean = false) {
        load(c)
        val now = System.currentTimeMillis()
        save(c, list.map { old ->
            var alarm = old
            if (alarm.snoozeAt > now) schedule(c, alarm.id, alarm.snoozeAt, true)
            else if (alarm.snoozeAt > 0L && alarm.snoozeAt < now - 60_000L) alarm = alarm.copy(snoozeAt = 0L)
            if (alarm.on) {
                val missedOnce = !clockChanged && alarm.days == 0 && alarm.at < now - 60_000L
                // One that is due this very minute is about to be delivered, so leave it alone.
                val dueNow = !clockChanged && alarm.at in (now - 60_000L)..now
                if (missedOnce) {
                    alarm = alarm.copy(on = false, at = 0L)
                } else if (!dueNow) {
                    alarm = alarm.copy(at = nextTime(alarm))
                    schedule(c, alarm.id, alarm.at, false)
                }
            }
            alarm
        })
    }
}
