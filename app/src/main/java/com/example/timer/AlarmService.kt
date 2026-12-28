package com.example.timer

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.media.*
import android.net.Uri
import android.os.*
import androidx.compose.runtime.*

/** What is ringing right now; the full-screen page follows this. */
internal data class Ring(val kind: Int, val detail: String, val alarm: Int = 0, val ended: String = AlarmState.ended)

internal object AlarmState {
    var ended = ""
    var current by mutableStateOf<Ring?>(null)
}

private const val CHANNEL = "alarm_ringing"
private const val NOTICE = 42

/** Plays the alarm until it is stopped or the ring time runs out. */
class AlarmService : Service() {
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var focus: AudioFocusRequest? = null
    private val handler = Handler(Looper.getMainLooper())
    private var missed = false

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent.action) {
            "stop" -> stopSelf()
            "snooze" -> {
                val alarm = intent.getIntExtra("alarm", 0)
                if (alarm > 0) {
                    Alarms.snooze(this, alarm)
                } else {
                    CountdownTimer.load(this)
                    CountdownTimer.snooze(this)
                }
                stopSelf()
            }
            "next" -> {
                Pomodoro.load(this)
                if (Pomodoro.endAt == 0L) Pomodoro.start(this)
                stopSelf()
            }
        }
        // Buttons carry an action; a new ring has none.
        if (intent.action != null) return START_NOT_STICKY

        val ring = Ring(intent.getIntExtra("kind", KIND_TIMER), intent.getStringExtra("detail") ?: "",
            intent.getIntExtra("alarm", 0))
        quiet()
        AlarmState.current = ring
        val notification = notification(ring)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTICE, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTICE, notification)
        }
        play(ring)
        // Over another app Android ignores this and shows the banner instead.
        if (TimerPrefs.fullScreen) runCatching { startActivity(screen()) }
        handler.postDelayed({
            missed = true
            stopSelf()
        }, ringMillis(ring))
        return START_NOT_STICKY
    }

    /** Clock alarms have to wake someone, so they ring for at least five minutes. */
    private fun ringMillis(ring: Ring) =
        (if (ring.kind == KIND_ALARM) maxOf(TimerPrefs.ringSeconds, 300) else TimerPrefs.ringSeconds) * 1000L

    private fun screen() = Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun action(name: String, code: Int, alarm: Int) = PendingIntent.getService(
        this, code, Intent(this, AlarmService::class.java).setAction(name).putExtra("alarm", alarm),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun builder(ring: Ring): Notification.Builder {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Timer alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null) // the service plays the chosen sound itself
                enableVibration(false)
            },
        )
        val open = PendingIntent.getActivity(
            this, 31, Intent(this, PomodoroActivity::class.java)
                .putExtra(
                    "mode",
                    when (ring.kind) {
                        KIND_POMODORO -> 0
                        KIND_ALARM -> 2
                        else -> 1
                    },
                ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(com.example.R.drawable.ic_notification)
            .setContentTitle(if (ring.kind == KIND_ALARM) "Alarm" else "Time's Up!")
            .setContentText(ring.detail)
            .setContentIntent(open)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
    }

    private fun notification(ring: Ring): Notification {
        fun button(label: String, name: String, code: Int) =
            Notification.Action.Builder(null, label, action(name, code, ring.alarm)).build()
        val builder = builder(ring).setOngoing(true).addAction(button("Stop", "stop", 32))
        if (ring.kind == KIND_TIMER || ring.kind == KIND_ALARM) builder.addAction(button("Snooze", "snooze", 33))
        if (ring.kind == KIND_POMODORO && !TimerPrefs.autoStart) builder.addAction(button("Start next", "next", 34))
        if (TimerPrefs.fullScreen) {
            builder.setFullScreenIntent(
                PendingIntent.getActivity(
                    this, 35, screen(), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
                true,
            )
        }
        return builder.build()
    }

    private fun play(ring: Ring) {
        val audio = getSystemService(AudioManager::class.java)
        val gain = if (ring.kind == KIND_POMODORO && !TimerPrefs.pauseMedia) {
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
        } else {
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
        }
        focus = AudioFocusRequest.Builder(gain).setAudioAttributes(attributes).build()
            .also { audio.requestAudioFocus(it) }

        val fallback = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val chosen = TimerPrefs.sound.takeIf { it.isNotEmpty() }?.let(Uri::parse)
        Alarms.load(this)
        val own = Alarms.list.firstOrNull { it.id == ring.alarm }?.sound?.takeIf { it.isNotEmpty() }?.let(Uri::parse)
        player = listOfNotNull(own, chosen, fallback).firstNotNullOfOrNull { uri ->
            val next = MediaPlayer()
            runCatching {
                next.setAudioAttributes(attributes)
                next.setDataSource(this, uri)
                next.isLooping = true
                next.prepare()
                next
            }.onFailure { next.release() }.getOrNull()
        }
        val top = TimerPrefs.volume / 100f
        val steps = if (TimerPrefs.gradual) 20 else 1
        fun raise(step: Int) {
            val level = top * step / steps
            player?.setVolume(level, level)
            if (step < steps) handler.postDelayed({ raise(step + 1) }, 750L)
        }
        raise(1)
        player?.start()

        if (TimerPrefs.vibrate) {
            @Suppress("DEPRECATION")
            val motor = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            motor.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 400), 0), attributes)
            vibrator = motor
        }
    }

    private fun quiet() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        vibrator?.cancel()
        vibrator = null
        focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
    }

    override fun onDestroy() {
        val ring = AlarmState.current
        quiet()
        AlarmState.current = null
        AlarmState.ended = ""
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (missed && ring != null) {
            getSystemService(NotificationManager::class.java)
                .notify(
                    NOTICE + 1,
                    builder(ring).setAutoCancel(true)
                        .apply { if (ring.kind == KIND_ALARM) setContentTitle("Missed alarm") }.build(),
                )
        }
        super.onDestroy()
    }
}
