package com.example.timer

import android.app.*
import android.content.*
import android.os.Build

internal const val KIND_POMODORO = 0
internal const val KIND_TIMER = 1
internal const val KIND_TEST = 2
internal const val KIND_ALARM = 3

private const val ACTION_RING = "ring"
private const val RING_ID = 21

/** Schedules the exact alarms and starts the ringing when one is due. */
internal object TimerAlarms {
    private fun pending(c: Context, id: Int, intent: Intent = Intent(c, PomodoroReceiver::class.java)) =
        PendingIntent.getBroadcast(
            c, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun exact(c: Context, at: Long, operation: PendingIntent) {
        val manager = c.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
        }
    }

    fun schedule(c: Context, id: Int, at: Long) = exact(c, at, pending(c, id))

    fun cancel(c: Context, id: Int) {
        c.getSystemService(AlarmManager::class.java).cancel(pending(c, id))
    }

    fun ring(c: Context, kind: Int, detail: String, alarm: Int = 0) {
        val service = Intent(c, AlarmService::class.java).putExtra("kind", kind).putExtra("detail", detail).putExtra("alarm", alarm)
        try {
            c.startForegroundService(service)
        } catch (_: Exception) {
            // Android refuses this from the background or at boot, but allows it from an exact alarm.
            val retry = Intent(c, PomodoroReceiver::class.java).setAction(ACTION_RING)
                .putExtra("kind", kind).putExtra("detail", detail).putExtra("alarm", alarm)
            exact(c, System.currentTimeMillis() + 1_000L, pending(c, RING_ID, retry))
        }
    }

    fun silence(c: Context) {
        c.stopService(Intent(c, AlarmService::class.java))
    }
}

/** Receives due alarms, and puts them back after a restart or an app update. */
class PomodoroReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_RING) {
            TimerAlarms.ring(context, intent.getIntExtra("kind", KIND_TIMER), intent.getStringExtra("detail") ?: "",
                intent.getIntExtra("alarm", 0))
            return
        }
        if (intent.action == ACTION_ALARM) {
            Alarms.fire(context, intent.getIntExtra("alarm", 0), intent.getBooleanExtra("snoozed", false))
            return
        }
        val clockChanged = intent.action == Intent.ACTION_TIMEZONE_CHANGED || intent.action == Intent.ACTION_TIME_CHANGED
        if (clockChanged || intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            Alarms.restore(context, clockChanged)
        }
        Pomodoro.load(context)
        CountdownTimer.load(context)
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            Pomodoro.restore(context)
            CountdownTimer.restore(context)
        }
        Pomodoro.finishIfDue(context)
        CountdownTimer.finishIfDue(context)
    }
}
