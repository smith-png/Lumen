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
import android.text.format.Formatter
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
private const val ASK_CHANNEL = "lumen_share_ask"
private const val ASK_NOTICE = 4811
private const val DONE_CHANNEL = "lumen_share_done"
private const val DONE_NOTICE = 4812
private const val ACCEPT = "accept"
private const val DECLINE = "decline"
private const val RECEIVE = "receive"
private const val SEND = "send"
private const val CANCEL = "cancel"
private const val INVITE = "invite"
private const val HOTSPOT = "hotspot"
private const val BROWSER = "browser"
private const val BROWSER_SEND = "browser_send"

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
            BROWSER -> start(false, null, intent.getBooleanExtra(HOTSPOT, false), browser = true)
            BROWSER_SEND -> start(true, null, intent.getBooleanExtra(HOTSPOT, false), browser = true)
            RECEIVE, SEND -> start(
                intent.action == SEND,
                intent.getStringExtra(INVITE),
                intent.getBooleanExtra(HOTSPOT, false),
            )
            ACCEPT, DECLINE -> {
                ShareState.answer(intent.action == ACCEPT)
                dismissAsk()
                if (job == null) stopSelf()
            }
            else -> {
                stop()
                ShareState.session = Session()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun start(sending: Boolean, code: String?, hotspot: Boolean, browser: Boolean = false) {
        stop()
        ShareState.session = Session(phase = if (sending) Phase.CONNECTING else Phase.STARTING, sending = sending)
        getSystemService(NotificationManager::class.java).apply {
            createNotificationChannel(NotificationChannel(CHANNEL, "Nearby Share", NotificationManager.IMPORTANCE_LOW))
            // Separate channels, so a request pops up while ongoing progress stays quiet.
            createNotificationChannel(
                NotificationChannel(ASK_CHANNEL, "Incoming files", NotificationManager.IMPORTANCE_HIGH),
            )
            createNotificationChannel(
                NotificationChannel(DONE_CHANNEL, "Finished transfers", NotificationManager.IMPORTANCE_DEFAULT),
            )
            cancel(DONE_NOTICE)
        }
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
        if (sending && (files.isEmpty() || (!browser && invite == null))) {
            fail("Nothing to send")
            finish()
            return
        }
        if (invite != null) ShareState.session = ShareState.session.copy(peer = invite.name)

        val current = Transfer(applicationContext)
        transfer = current
        job = scope.launch {
            val notices = launch {
                val manager = getSystemService(NotificationManager::class.java)
                var asked = false
                while (isActive) {
                    delay(500)
                    val asking = ShareState.session.phase == Phase.ASKING
                    if (asking && !asked) manager.notify(ASK_NOTICE, askNotice())
                    if (!asking && asked) dismissAsk()
                    asked = asking
                    manager.notify(NOTICE, notice())
                }
            }
            try {
                kotlinx.coroutines.withContext(Dispatchers.IO) {
                    if (browser) {
                        // Give a replaced session a moment to free the port.
                        if (hotspot) delay(1_500)
                        if (sending) current.sendToBrowser(files, hotspot) else current.receiveFromBrowser(hotspot)
                    } else if (invite != null) {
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
                if (!sending) {
                    val count = ShareState.session.count
                    finished(
                        if (count == 1) "Received 1 file" else "Received $count files",
                        "From ${ShareState.session.peer}. Tap to open",
                    )
                }
            } catch (e: Exception) {
                // A cancelled or replaced session must not overwrite what the page shows now.
                if (isActive && transfer === current && ShareState.session.phase != Phase.DONE) {
                    android.util.Log.w("LumenShare", "Transfer failed", e)
                    val moving = ShareState.session.phase == Phase.TRANSFER
                    if (moving) ShareHistory.record(applicationContext, ShareState.session, false)
                    fail(
                        when {
                            e is ShareException -> e.message.orEmpty()
                            freeBytes() < 50L * 1024 * 1024 -> "Storage is full"
                            e is SecurityException -> "A permission is off, or a file can no longer be read"
                            e is javax.net.ssl.SSLHandshakeException -> "Couldn't verify the receiver. Scan the code again"
                            e is java.net.SocketTimeoutException -> "The other device stopped responding"
                            browser -> "Connection lost. Start again and scan the new code"
                            else -> "Connection lost. Send the same files again to resume"
                        },
                    )
                    if (moving) finished("Transfer stopped", ShareState.session.message)
                }
            } finally {
                notices.cancel()
                if (transfer === current) dismissAsk()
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
        dismissAsk()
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

    private fun dismissAsk() = getSystemService(NotificationManager::class.java).cancel(ASK_NOTICE)

    private fun page() = PendingIntent.getActivity(
        this, 0, Intent(this, ShareActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun reply(action: String, request: Int) = PendingIntent.getService(
        this, request, Intent(this, ShareService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun askNotice(): Notification {
        val session = ShareState.session
        val what = if (session.count == 1) "1 file" else "${session.count} files"
        return NotificationCompat.Builder(this, ASK_CHANNEL)
            .setSmallIcon(com.example.R.drawable.ic_notification)
            .setContentTitle("${session.peer} wants to send $what")
            .setContentText(Formatter.formatShortFileSize(this, session.total))
            .setContentIntent(page())
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .addAction(0, "Accept", reply(ACCEPT, 2))
            .addAction(0, "Decline", reply(DECLINE, 3))
            .build()
    }

    private fun finished(title: String, text: String) {
        getSystemService(NotificationManager::class.java).notify(
            DONE_NOTICE,
            NotificationCompat.Builder(this, DONE_CHANNEL)
                .setSmallIcon(com.example.R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(page())
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun notice(): Notification {
        val session = ShareState.session
        val text = when (session.phase) {
            Phase.SHOWING_CODE -> if (session.sending) "Waiting for the iPhone" else "Waiting for the sender"
            Phase.ASKING -> "Open to accept from ${session.peer}"
            Phase.AWAITING -> "Waiting for ${session.peer} to accept"
            Phase.TRANSFER -> if (session.sending) "Sending to ${session.peer}" else "Receiving from ${session.peer}"
            else -> "Connecting"
        }
        val cancel = PendingIntent.getService(
            this, 1, Intent(this, ShareService::class.java).setAction(CANCEL), PendingIntent.FLAG_IMMUTABLE,
        )
        val percent = if (session.total > 0) (session.moved * 100 / session.total).toInt() else 0
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(com.example.R.drawable.ic_notification)
            .setContentTitle("Nearby Share")
            .setContentText(text)
            .setContentIntent(page())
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

        fun receiveFromBrowser(context: Context, hotspot: Boolean = false) =
            run(context, Intent().setAction(BROWSER).putExtra(HOTSPOT, hotspot))

        fun sendToBrowser(context: Context, hotspot: Boolean = false) =
            run(context, Intent().setAction(BROWSER_SEND).putExtra(HOTSPOT, hotspot))

        fun send(context: Context, code: String) = run(context, Intent().setAction(SEND).putExtra(INVITE, code))

        private fun run(context: Context, intent: Intent) {
            ContextCompat.startForegroundService(context, intent.setClass(context, ShareService::class.java))
        }

        fun cancel(context: Context) {
            context.startService(Intent(context, ShareService::class.java).setAction(CANCEL))
        }
    }
}
