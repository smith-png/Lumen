package com.example.share

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.IBinder
import android.os.PowerManager
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val CHANNEL = "lumen_share"
private const val NOTICE = 4810
private const val RECEIVE = "receive"
private const val SEND = "send"
private const val CANCEL = "cancel"
private const val INVITE = "invite"
private const val HOTSPOT = "hotspot"

/** Keeps a transfer alive with the screen off or the app in the background. */
@RequiresApi(29)
class ShareService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var transfer: Transfer? = null
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            RECEIVE, SEND -> start(
                intent.action == SEND,
                intent.getStringExtra(INVITE),
                intent.getBooleanExtra(HOTSPOT, false),
            )
            else -> {
                stop()
                ShareState.session = Session()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun start(sending: Boolean, code: String?, hotspot: Boolean) {
        stop()
        ShareState.session = Session(phase = if (sending) Phase.CONNECTING else Phase.STARTING, sending = sending)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Nearby Share", NotificationManager.IMPORTANCE_LOW),
        )
        try {
            ServiceCompat.startForeground(
                this, NOTICE, notice(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
        } catch (e: Exception) {
            fail("Android didn't allow the transfer to start")
            stopSelf()
            return
        }
        lock()

        val invite = code?.let { Invite.decode(it) }
        val files = ShareState.picked
        if (sending && (invite == null || files.isEmpty())) {
            fail("Nothing to send")
            finish()
            return
        }
        if (invite != null) ShareState.session = ShareState.session.copy(peer = invite.name)

        val current = Transfer(applicationContext)
        transfer = current
        job = scope.launch {
            val notices = launch {
                while (isActive) {
                    delay(1_000)
                    getSystemService(NotificationManager::class.java).notify(NOTICE, notice())
                }
            }
            try {
                kotlinx.coroutines.withContext(Dispatchers.IO) {
                    if (invite != null) {
                        current.send(invite, files)
                    } else {
                        // Give a replaced direct link a moment to shut before the hotspot starts.
                        if (hotspot) delay(1_500)
                        current.receive(hotspot)
                    }
                }
                if (sending) {
                    ShareState.release(applicationContext, files)
                    ShareState.picked = emptyList()
                }
                ShareHistory.record(applicationContext, ShareState.session, true)
            } catch (e: Exception) {
                // A cancelled or replaced session must not overwrite what the page shows now.
                if (isActive && transfer === current && ShareState.session.phase != Phase.DONE) {
                    android.util.Log.w("LumenShare", "Transfer failed", e)
                    if (ShareState.session.phase == Phase.TRANSFER) {
                        ShareHistory.record(applicationContext, ShareState.session, false)
                    }
                    fail(
                        when {
                            e is ShareException -> e.message.orEmpty()
                            freeBytes() < 50L * 1024 * 1024 -> "Storage is full"
                            e is SecurityException -> "A permission is off, or a file can no longer be read"
                            e is javax.net.ssl.SSLHandshakeException -> "Couldn't verify the receiver. Scan the code again"
                            e is java.net.SocketTimeoutException -> "The other device stopped responding"
                            else -> "Connection lost. Send the same files again to resume"
                        },
                    )
                }
            } finally {
                notices.cancel()
                if (transfer === current) finish()
            }
        }
    }

    private fun fail(message: String) {
        ShareState.session = ShareState.session.copy(phase = Phase.FAILED, message = message, code = "")
    }

    private fun stop() {
        val old = transfer
        if (old != null && ShareState.session.phase == Phase.TRANSFER) {
            ShareHistory.record(applicationContext, ShareState.session, false)
        }
        transfer = null
        job?.cancel()
        job = null
        old?.abort()
        unlock()
    }

    private fun finish() {
        unlock()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    @Suppress("DEPRECATION")
    private fun lock() {
        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "lumen:share")
            .apply { acquire(6 * 60 * 60 * 1000L) }
        wifi = applicationContext.getSystemService(WifiManager::class.java)
            .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "lumen:share")
            .apply { acquire() }
    }

    private fun unlock() {
        wake?.takeIf { it.isHeld }?.release()
        wifi?.takeIf { it.isHeld }?.release()
        wake = null
        wifi = null
    }

    private fun notice(): Notification {
        val session = ShareState.session
        val text = when (session.phase) {
            Phase.SHOWING_CODE -> "Waiting for the sender"
            Phase.ASKING -> "Open to accept from ${session.peer}"
            Phase.AWAITING -> "Waiting for ${session.peer} to accept"
            Phase.TRANSFER -> if (session.sending) "Sending to ${session.peer}" else "Receiving from ${session.peer}"
            else -> "Connecting"
        }
        val page = PendingIntent.getActivity(
            this, 0, Intent(this, ShareActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val cancel = PendingIntent.getService(
            this, 1, Intent(this, ShareService::class.java).setAction(CANCEL), PendingIntent.FLAG_IMMUTABLE,
        )
        val percent = if (session.total > 0) (session.moved * 100 / session.total).toInt() else 0
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_share_notice)
            .setContentTitle("Nearby Share")
            .setContentText(text)
            .setContentIntent(page)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .apply { if (session.phase == Phase.TRANSFER) setProgress(100, percent, false) }
            .addAction(0, "Cancel", cancel)
            .build()
    }

    override fun onDestroy() {
        stop()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        fun receive(context: Context, hotspot: Boolean = false) =
            run(context, Intent().setAction(RECEIVE).putExtra(HOTSPOT, hotspot))

        fun send(context: Context, code: String) = run(context, Intent().setAction(SEND).putExtra(INVITE, code))

        private fun run(context: Context, intent: Intent) {
            ContextCompat.startForegroundService(context, intent.setClass(context, ShareService::class.java))
        }

        fun cancel(context: Context) {
            context.startService(Intent(context, ShareService::class.java).setAction(CANCEL))
        }
    }
}
