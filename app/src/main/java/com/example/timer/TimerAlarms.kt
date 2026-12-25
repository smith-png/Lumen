package com.example.timer

import android.app.*
import android.content.*
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build

/** Alarms and "time is up" notifications shared by both timers. */
internal object TimerAlarms {
    private fun pending(c: Context, id: Int) = PendingIntent.getBroadcast(
        c, id, Intent(c, PomodoroReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(c: Context, id: Int, at: Long) {
        stop(c, id) // silence an earlier alarm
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

    fun stop(c: Context, id: Int) {
        c.getSystemService(NotificationManager::class.java).cancel(id)
    }

    /** Tapping the notification opens the timer page on [mode]. */
    fun notify(c: Context, id: Int, channel: String, name: String, title: String, text: String? = null, mode: Int = 0) {
        val manager = c.getSystemService(NotificationManager::class.java)
        // A channel's sound can't be changed once created, so the alarm uses a new channel id.
        val alarmChannel = "${channel}_alarm"
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        manager.createNotificationChannel(
            NotificationChannel(alarmChannel, "$name alarm", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(sound, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 600, 400)
            },
        )
        val stopIntent = PendingIntent.getBroadcast(
            c, id + 100, Intent(c, PomodoroReceiver::class.java).setAction("stop").putExtra("id", id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val open = PendingIntent.getActivity(
            c, id + 1, Intent(c, PomodoroActivity::class.java).putExtra("mode", mode),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val alarm = Notification.Builder(c, alarmChannel)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open).setAutoCancel(true)
                .setCategory(Notification.CATEGORY_ALARM)
                .setDeleteIntent(stopIntent)
                .addAction(Notification.Action.Builder(null, "Stop", stopIntent).build())
                .setTimeoutAfter(60_000L)
                .build()
        alarm.flags = alarm.flags or Notification.FLAG_INSISTENT // repeat until stopped
        manager.notify(id, alarm)
    }
}

class PomodoroReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == "stop") {
            TimerAlarms.stop(context, intent.getIntExtra("id", 0))
            return
        }
        Pomodoro.load(context)
        Pomodoro.finishIfDue(context)
        CountdownTimer.load(context)
        CountdownTimer.finishIfDue(context)
    }
}
