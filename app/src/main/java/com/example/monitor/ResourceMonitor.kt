package com.example.monitor

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.net.TrafficStats
import android.os.Build
import android.os.Bundle
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.lang.ref.WeakReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One second of what Lumen used. */
data class Sample(
    val cpu: Float, // percent of all the device's cores
    val memory: Long, // bytes
    val free: Long, // bytes free on the device
    val down: Long, // bytes per second
    val up: Long,
    val frames: Int,
    val slow: Int,
    val threads: Int,
)

/** Samples while Lumen is on screen, so the graphs are already filled when opened. */
object ResourceMonitor {
    private const val SHORT = 60
    private const val LONG = 300

    var samples by mutableStateOf(emptyList<Sample>())
        private set
    var keep by mutableStateOf(false)
        private set

    private val scope = MainScope()
    private var job: Job? = null
    var open by mutableStateOf(false)
        private set
    var pinned by mutableStateOf<Int?>(null)
    private var visible = 0
    private var activity = WeakReference<Activity>(null)
    private var watched: Window? = null
    private var frames = 0
    private var slow = 0

    private val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
        frames++
        val allowed = if (Build.VERSION.SDK_INT >= 31) {
            metrics.getMetric(FrameMetrics.DEADLINE)
        } else {
            25_000_000L // one and a half frames at 60 Hz
        }
        if (metrics.getMetric(FrameMetrics.TOTAL_DURATION) > allowed) slow++
    }

    /** Remembers which screen is in front, so its frames can be counted. */
    fun attach(app: Application) {
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: Activity) {
                activity = WeakReference(a)
                if (job != null) watch(a.window)
            }
            override fun onActivityPaused(a: Activity) {
                if (watched === a.window) watch(null)
            }
            override fun onActivityCreated(a: Activity, state: Bundle?) {}
            override fun onActivityStarted(a: Activity) {
                visible++
                activity = WeakReference(a)
                start(app)
            }
            override fun onActivityStopped(a: Activity) {
                visible--
                if (visible <= 0 && !keep && !a.isChangingConfigurations) stop()
            }
            override fun onActivitySaveInstanceState(a: Activity, state: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })
    }

    fun show() {
        open = true
        start(app = activity.get()?.applicationContext as? Application)
    }

    fun hide() {
        open = false
    }

    fun keepRecording(on: Boolean) {
        keep = on
        if (!on) {
            samples = samples.takeLast(SHORT)
            if (visible <= 0) stop()
        }
    }

    private fun watch(window: Window?) {
        watched?.let { runCatching { it.removeOnFrameMetricsAvailableListener(listener) } }
        watched = window
        window?.let { runCatching { it.addOnFrameMetricsAvailableListener(listener, Handler(Looper.getMainLooper())) } }
    }

    private fun start(app: Application?) {
        if (job != null || app == null) return
        val memory = app.getSystemService(ActivityManager::class.java)
        val uid = Process.myUid()
        watch(activity.get()?.window)
        job = scope.launch {
            var time = SystemClock.elapsedRealtime()
            var cpu = Process.getElapsedCpuTime()
            var rx = TrafficStats.getUidRxBytes(uid)
            var tx = TrafficStats.getUidTxBytes(uid)
            frames = 0
            slow = 0
            var pss = 0L
            var tick = 0
            while (true) {
                delay(1_000)
                val now = SystemClock.elapsedRealtime()
                val cpuNow = Process.getElapsedCpuTime()
                val rxNow = TrafficStats.getUidRxBytes(uid)
                val txNow = TrafficStats.getUidTxBytes(uid)
                val span = (now - time).coerceAtLeast(1)
                val drawn = frames
                val late = slow
                frames = 0
                slow = 0
                // Reading memory is the costly part, so it is read less often when nobody is looking.
                val readMemory = open || pinned != null || tick++ % 5 == 0
                val sample = withContext(Dispatchers.Default) {
                    val info = ActivityManager.MemoryInfo().also { memory.getMemoryInfo(it) }
                    Sample(
                        cpu = (100f * (cpuNow - cpu) / span / Runtime.getRuntime().availableProcessors()).coerceIn(0f, 100f),
                        memory = if (readMemory) (Debug.getPss() * 1024).also { pss = it } else pss,
                        free = info.availMem,
                        down = (rxNow - rx).coerceAtLeast(0) * 1000 / span,
                        up = (txNow - tx).coerceAtLeast(0) * 1000 / span,
                        frames = (drawn * 1000L / span).toInt(),
                        slow = late,
                        threads = threadCount(),
                    )
                }
                time = now
                cpu = cpuNow
                rx = rxNow
                tx = txNow
                samples = (samples + sample).takeLast(if (keep) LONG else SHORT)
            }
        }
    }

    private fun stop() {
        job?.cancel()
        job = null
        watch(null)
        samples = emptyList()
    }

    private fun threadCount(): Int = runCatching {
        File("/proc/self/status").useLines { lines ->
            lines.first { it.startsWith("Threads:") }.substringAfter(':').trim().toInt()
        }
    }.getOrDefault(Thread.activeCount())
}
