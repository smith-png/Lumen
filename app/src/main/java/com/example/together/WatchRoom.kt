package com.example.together

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import com.example.BuildConfig
import okhttp3.*
import org.json.JSONObject
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class FileId(val size: Long, val duration: Long, val hash: String)

/** Size plus a SHA-256 of the first and last MiB. Call off the main thread. */
fun fileId(context: Context, uri: Uri, duration: Long): FileId? = runCatching {
    context.contentResolver.openFileDescriptor(uri, "r")!!.use { fd ->
        FileInputStream(fd.fileDescriptor).channel.use { ch ->
            val size = ch.size()
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteBuffer.allocate(1 shl 20)
            for (start in listOf(0L, maxOf(0L, size - buf.capacity()))) {
                buf.clear()
                var at = start
                while (buf.hasRemaining()) { val n = ch.read(buf, at); if (n <= 0) break; at += n }
                buf.flip(); md.update(buf)
            }
            FileId(size, duration, md.digest().joinToString("") { "%02x".format(it) })
        }
    }
}.getOrNull()

/** One watch together room. All methods run on the main thread. */
class WatchRoom(private val player: Player, private val file: FileId, val code: String, val host: Boolean) {
    var status by mutableStateOf("Connecting…"); private set
    var offsetMs by mutableLongStateOf(0L)
    var needsOffset by mutableStateOf(false); private set
    private var matched = host
    private var closed = false
    private var socket: WebSocket? = null
    private var ref = 0
    private var quietUntil = 0L
    private var speed = player.playbackParameters.speed
    private var nudged = speed
    private val me = UUID.randomUUID().toString()
    private val topic = "realtime:watch-$code"
    private val main = Handler(Looper.getMainLooper())
    private val client = OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build()

    private val tick = object : Runnable {
        var n = 0
        override fun run() {
            if (++n % 8 == 0) push("phoenix", "heartbeat", JSONObject())
            if (host) sendState() else if (!matched) send("hello")
            main.postDelayed(this, 3000)
        }
    }
    private val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(play: Boolean, reason: Int) {
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST ||
                reason == Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE) userAction()
        }
        override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) userAction()
        }
        override fun onPlaybackParametersChanged(p: PlaybackParameters) {
            if (abs(p.speed - nudged) > 0.001f) { speed = p.speed; nudged = p.speed; userAction() }
        }
    }

    init { player.addListener(listener); connect(); main.post(tick) }

    private fun connect() {
        val url = BuildConfig.SUPABASE_URL.trimEnd('/') +
            "/realtime/v1/websocket?vsn=1.0.0&apikey=" + BuildConfig.SUPABASE_KEY
        socket = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) = post {
                val config = JSONObject().put("broadcast", JSONObject().put("self", false))
                push(topic, "phx_join", JSONObject().put("config", config))
            }
            override fun onMessage(webSocket: WebSocket, text: String) = post { receive(JSONObject(text)) }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = retry()
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = retry()
        })
    }

    private fun post(block: () -> Unit) { main.post { if (!closed) block() } }
    private fun retry() = post {
        status = "Disconnected. Retrying…"
        main.postDelayed({ if (!closed) connect() }, 3000)
    }

    private fun push(to: String, event: String, payload: JSONObject) {
        socket?.send(JSONObject().put("topic", to).put("event", event)
            .put("payload", payload).put("ref", (++ref).toString()).toString())
    }

    private fun send(type: String, body: JSONObject = JSONObject()) {
        body.put("from", me)
        push(topic, "broadcast", JSONObject().put("type", "broadcast").put("event", type).put("payload", body))
    }

    private fun sendState() = send("state", JSONObject()
        .put("playing", player.playWhenReady)
        .put("pos", player.currentPosition - offsetMs)
        .put("speed", speed.toDouble())
        .put("host", host)
        .put("size", file.size).put("duration", file.duration).put("hash", file.hash))

    private fun userAction() {
        if (matched && SystemClock.elapsedRealtime() > quietUntil) sendState()
    }

    private fun receive(m: JSONObject) {
        val payload = m.optJSONObject("payload") ?: return
        when (m.optString("event")) {
            "phx_reply" -> if (m.optString("topic") == topic) {
                status = if (payload.optString("status") != "ok") "Could not join. Check the Supabase settings."
                    else if (host) "Room open. Share the code." else "Looking for the host…"
            }
            "broadcast" -> {
                val body = payload.optJSONObject("payload") ?: return
                when (payload.optString("event")) {
                    "hello" -> if (host) sendState()
                    "state" -> apply(body)
                }
            }
        }
    }

    private fun apply(s: JSONObject) {
        if (!matched) {
            if (!s.optBoolean("host")) return
            val same = s.getString("hash") == file.hash && s.getLong("size") == file.size
            if (!same && abs(s.getLong("duration") - file.duration) > 60_000) {
                status = "This is a different video. Leave and open the matching one."
                return
            }
            matched = true
            needsOffset = !same
        }
        status = if (needsOffset) "Connected. Your version differs, adjust the offset." else "Connected"
        quietUntil = SystemClock.elapsedRealtime() + 800
        val playing = s.getBoolean("playing")
        val target = (s.getLong("pos") + offsetMs).coerceIn(0L, file.duration)
        val drift = target - player.currentPosition
        speed = s.getDouble("speed").toFloat()
        if (player.playWhenReady != playing) player.playWhenReady = playing
        if (abs(drift) > (if (playing) 2000 else 500)) player.seekTo(target)
        nudged = if (playing && abs(drift) in 300L..2000L) speed * (if (drift > 0) 1.05f else 0.95f) else speed
        if (abs(player.playbackParameters.speed - nudged) > 0.001f) player.setPlaybackSpeed(nudged)
    }

    fun close() {
        closed = true
        main.removeCallbacksAndMessages(null)
        player.removeListener(listener)
        player.setPlaybackSpeed(speed)
        socket?.close(1000, null)
    }
}
