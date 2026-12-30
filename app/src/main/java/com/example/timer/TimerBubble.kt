package com.example.timer

import android.app.Activity
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.ui.theme.AccentStore
import kotlin.math.abs

private const val BUBBLE_CHANNEL = "lumen_bubble"
private const val BUBBLE_NOTICE = 4820
private const val MANUAL = "manual"
private const val CLOSE = "close"

/**
 * A small floating countdown over other apps. It appears by itself when Lumen is left
 * with a timer or Pomodoro running, or from the Float button. The clock never shows it.
 */
class TimerBubbleService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var view: BubbleView? = null
    private val tick = object : Runnable {
        override fun run() {
            val state = current()
            if (state == null) {
                stopSelf()
                return
            }
            view?.show(state.first, state.second, state.third)
            handler.postDelayed(this, 500L)
        }
    }

    /** Text, fraction left and mode of the countdown that ends first. */
    private fun current(): Triple<String, Float, Int>? {
        val now = System.currentTimeMillis()
        val pomodoro = Pomodoro.endAt.takeIf { it > 0L }
        val timer = CountdownTimer.endAt.takeIf { it > 0L }
        val mode = when {
            pomodoro != null && (timer == null || pomodoro <= timer) -> 0
            timer != null -> 1
            else -> return null
        }
        val left = ((if (mode == 0) Pomodoro.endAt else CountdownTimer.endAt) - now).coerceAtLeast(0L)
        val total = if (mode == 0) Pomodoro.total() else CountdownTimer.total
        // Rounded up, as a countdown should read.
        return Triple(clockOf(left + 999L), (left.toFloat() / total).coerceIn(0f, 1f), mode)
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == CLOSE) {
            manual = false
            stopSelf()
            return START_NOT_STICKY
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(BUBBLE_CHANNEL, "Floating timer", NotificationManager.IMPORTANCE_MIN),
        )
        val started = runCatching {
            ServiceCompat.startForeground(
                this, BUBBLE_NOTICE, notice(),
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
            )
            // Unwanted if Lumen came back before this ran; it must still go foreground first.
            if (wanted && view == null) add()
        }.isSuccess
        if (!started || !wanted) {
            stopSelf()
            return START_NOT_STICKY
        }
        handler.removeCallbacks(tick)
        tick.run()
        return START_NOT_STICKY
    }

    private fun notice(): Notification = NotificationCompat.Builder(this, BUBBLE_CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle("Floating timer")
        .setOngoing(true)
        .addAction(
            0, "Close",
            PendingIntent.getService(
                this, 0, Intent(this, TimerBubbleService::class.java).setAction(CLOSE), PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        .build()

    private fun add() {
        val windows = getSystemService(WindowManager::class.java)
        val density = resources.displayMetrics.density
        val size = (76 * density).toInt()
        val params = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val saved = getSharedPreferences("lumen_bubble", MODE_PRIVATE)
            x = saved.getInt("x", (16 * density).toInt())
            y = saved.getInt("y", (96 * density).toInt())
        }
        val bubble = BubbleView(this, AccentStore.current.color.toArgb())
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        var held = false
        val hold = Runnable {
            held = true
            manual = false
            stopSelf()
        }
        bubble.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                    moved = false
                    held = false
                    handler.postDelayed(hold, 700L)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!moved && (abs(dx) > slop || abs(dy) > slop)) {
                        moved = true
                        handler.removeCallbacks(hold)
                    }
                    if (moved && !held) {
                        params.x = (startX + dx).toInt()
                        params.y = (startY + dy).toInt()
                        runCatching { windows.updateViewLayout(v, params) }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(hold)
                    if (moved) {
                        getSharedPreferences("lumen_bubble", MODE_PRIVATE).edit()
                            .putInt("x", params.x).putInt("y", params.y).apply()
                    } else if (!held && event.actionMasked == MotionEvent.ACTION_UP) {
                        open()
                    }
                }
            }
            true
        }
        windows.addView(bubble, params)
        view = bubble
    }

    private fun open() {
        val mode = current()?.third ?: 0
        manual = false
        startActivity(
            Intent(this, com.example.MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra("module", "TIMERS")
                .putExtra("mode", mode),
        )
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        view?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }
        view = null
        instance = null
        super.onDestroy()
    }

    companion object {
        /** True while a bubble asked for by hand should stay, even inside Lumen. */
        private var manual = false
        private var wanted = false
        private var instance: TimerBubbleService? = null

        fun allowed(context: Context) = Settings.canDrawOverlays(context)

        fun askPermission(context: Context) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }

        private fun start(context: Context, byHand: Boolean) {
            wanted = true
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, TimerBubbleService::class.java).setAction(if (byHand) MANUAL else null),
                )
            }
        }

        /** The Float button. */
        fun float(context: Context) {
            if (!allowed(context)) {
                askPermission(context)
                return
            }
            manual = true
            start(context, true)
        }

        /** Shows the bubble when the last Lumen screen is left, and hides it on return. */
        fun watch(app: Application) {
            app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
                var visible = 0

                override fun onActivityStarted(activity: Activity) {
                    if (visible++ == 0 && !manual) {
                        wanted = false
                        instance?.stopSelf()
                    }
                }

                override fun onActivityStopped(activity: Activity) {
                    if (--visible > 0 || activity.isChangingConfigurations) return
                    Pomodoro.load(app)
                    CountdownTimer.load(app)
                    val running = Pomodoro.endAt > 0L || CountdownTimer.endAt > 0L
                    if (running && TimerPrefs.bubble && allowed(app)) start(app, false)
                }

                override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
                override fun onActivityResumed(activity: Activity) = Unit
                override fun onActivityPaused(activity: Activity) = Unit
                override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
                override fun onActivityDestroyed(activity: Activity) = Unit
            })
        }
    }
}

private class BubbleView(context: Context, private val accent: Int) : View(context) {
    private var text = ""
    private var part = 1f
    private var label = ""
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = RectF()

    fun show(time: String, fraction: Float, mode: Int) {
        text = time
        part = fraction
        label = if (mode == 0) Pomodoro.phase.label.substringBefore(' ') else "Timer"
        contentDescription = "$label, $time left"
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val centre = width / 2f
        val stroke = width * 0.065f
        paint.style = Paint.Style.FILL
        paint.color = 0xF2000000.toInt()
        canvas.drawCircle(centre, centre, centre, paint)
        ring.set(stroke, stroke, width - stroke, height - stroke)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = 0x33FFFFFF
        canvas.drawOval(ring, paint)
        paint.color = accent
        canvas.drawArc(ring, -90f, 360f * part, false, paint)
        paint.style = Paint.Style.FILL
        paint.color = 0xFFFFFFFF.toInt()
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT_BOLD
        paint.textSize = width * if (text.length > 5) 0.17f else 0.23f
        canvas.drawText(text, centre, centre + paint.textSize * 0.2f, paint)
        paint.typeface = Typeface.DEFAULT
        paint.color = 0xB3FFFFFF.toInt()
        paint.textSize = width * 0.13f
        canvas.drawText(label, centre, centre + width * 0.25f, paint)
    }
}
