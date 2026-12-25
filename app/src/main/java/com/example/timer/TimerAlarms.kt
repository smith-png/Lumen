package com.example.timer

import android.app.*
import android.content.*
import android.os.Build

/** Alarms and "time is up" notifications shared by both timers. */
internal object TimerAlarms {
    private fun pending(c: Context, id: Int) = PendingIntent.getBroadcast(
        c, id, Intent(c, PomodoroReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(c: Context, id: Int, at: Long) {
        val manager = c.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(c, id))
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(c, id))
        }
    }

    fun cancel(c: Context, id: Int) {
        c.getSystemService(AlarmManager::class.java).cancel(pending(c, id))
    }

    /** Tapping the notification opens the timer page on [mode]. */
    fun notify(c: Context, id: Int, channel: String, name: String, title: String, text: String? = null, mode: Int = 0) {
        val manager = c.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(channel, name, NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(
            c, id + 1, Intent(c, PomodoroActivity::class.java).putExtra("mode", mode),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            id,
            Notification.Builder(c, channel)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open).setAutoCancel(true).build(),
        )
    }
}

class PomodoroReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Pomodoro.load(context)
        Pomodoro.finishIfDue(context)
        CountdownTimer.load(context)
        CountdownTimer.finishIfDue(context)
    }
}
