package com.example.together

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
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

data class ChatMessage(val id: Int, val name: String, val text: String, val mine: Boolean)

/** One watch together room. All methods run on the main thread. */
class WatchRoom(private val context: Context, private val player: Player, private var file: FileId, val code: String, startsAsHost: Boolean, private val name: String) {
    /** Fixed for the room's life, even if another link is opened meanwhile. */
    val server = Together.current
    data class Member(val id: String, val name: String, val joined: Long, val seen: Long)
    var host by mutableStateOf(startsAsHost); private set
    var hostOnly by mutableStateOf(false); private set
    /** The host's message to people joining. It travels with the room and is never stored. */
    var hostNote by mutableStateOf(""); private set
    var pauseOnLeave by mutableStateOf(false)
    var over by mutableStateOf(false); private set
    var note by mutableStateOf(""); private set
    var members by mutableStateOf(mapOf<String, Member>()); private set
    var messages by mutableStateOf(listOf<ChatMessage>()); private set
    var incoming by mutableStateOf<ChatMessage?>(null); private set
    private var sent = 0
    private var mediaId = player.currentMediaItem?.mediaId
    private var switching = false
    /** The host's file as last seen, and whether this device has that exact copy. */
    private var hostHash = ""
    private var exact = false
    private var awaiting = false
    private var rev = 0
    private var applying = false
    private var setPlaying = false
    private var setPosition = 0L
    var reaction by mutableStateOf<Pair<Int, String>?>(null); private set
    private var reactions = 0
    private var hostId = ""
    private var epoch = if (startsAsHost) 1 else 0
    private var online = false
    private val joined = System.currentTimeMillis()
    var status by mutableStateOf("Connecting…"); private set
    var offsetMs by mutableLongStateOf(0L)
    var needsOffset by mutableStateOf(false); private set
    private var matched = startsAsHost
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
            if (!matched) send("hello")
            if (host && n % 100 == 0) Together.touchRoom(server, code)
            // Presence every 15 s and sync every 6 s, to save Realtime messages.
            if (matched || hostHash.isNotEmpty()) {
                if (n % 5 == 0) beat()
                prune()
                if (host && n % 2 == 0) sendState()
            }
            main.postDelayed(this, 3000)
        }
    }
    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId
            if (id == mediaId) return
            // Leaves only when the player closes. Another video stays in the same room.
            if (id == null) { close(); if (Together.room === this@WatchRoom) Together.room = null }
            else retarget(id)
        }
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

    init {
        com.example.playback.PlayerTools.clearRepeat()
        player.addListener(listener); connect(); main.post(tick)
    }

    private fun retarget(id: String) {
        mediaId = id
        switching = true
        awaiting = false
        if (!host) matched = false
        status = "Changing video…"
        load(id, 0)
    }

    /** Waits for the new video to be ready, then reads its file id off the main thread. */
    private fun load(id: String, tries: Int) {
        if (closed || mediaId != id) return
        val item = player.currentMediaItem
        val uri = item?.localConfiguration?.uri ?: item?.requestMetadata?.mediaUri
        val duration = player.duration
        if (item?.mediaId != id || uri == null || duration <= 0) {
            if (tries < 50) main.postDelayed({ load(id, tries + 1) }, 200)
            else status = "Could not read this video."
            return
        }
        Thread {
            val next = fileId(context, uri, duration)
            post {
                if (mediaId != id) return@post
                if (next == null) { status = "Could not read this video."; return@post }
                file = next
                switching = false
                offsetMs = 0L
                needsOffset = false
                if (host) { rev++; status = "Room open. Share the code."; sendState() } else send("hello")
            }
        }.start()
    }

    /** The guest picked the video that is already open, so no transition will follow. */
    fun rematch(id: String) {
        if (id == mediaId) { awaiting = false; matched = false; send("hello") }
    }

    private fun connect() {
        socket = client.newWebSocket(Request.Builder().url(Together.socketUrl(server)).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) = post {
                val config = JSONObject().put("broadcast", JSONObject().put("self", false)).put("private", true)
                push(topic, "phx_join", JSONObject().put("config", config))
            }
            override fun onMessage(webSocket: WebSocket, text: String) = post { receive(JSONObject(text)) }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = retry()
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = retry()
        })
    }

    private fun post(block: () -> Unit) { main.post { if (!closed) block() } }
    private fun retry() = post {
        online = false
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

    private fun beat() = send("beat", JSONObject().put("name", name).put("joined", joined))

    private fun sendState(cmd: Boolean = false) {
        // Never pair the old file with the new video's position.
        if (switching || player.currentMediaItem?.mediaId != mediaId) return
        send("state", JSONObject()
        .put("cmd", cmd).put("rev", rev).put("name", name).put("epoch", epoch).put("hostOnly", hostOnly)
        .put("playing", player.playWhenReady)
        .put("pos", player.currentPosition - offsetMs)
        .put("speed", speed.toDouble())
        .put("host", host)
        .put("note", hostNote)
        .put("size", file.size).put("duration", file.duration).put("hash", file.hash))
    }

    private fun userAction() {
        if (!matched || over || applying || switching || Together.scrubbing) return
        if (player.currentMediaItem?.mediaId != mediaId) return
        // The player repeating what was just applied is not a command.
        if (SystemClock.elapsedRealtime() <= quietUntil && player.playWhenReady == setPlaying &&
            abs(player.currentPosition - setPosition) < 1500 &&
            abs(player.playbackParameters.speed - nudged) < 0.001f) return
        if (hostOnly && !host) { note = "Only the host can control playback"; send("hello") }
        else { rev++; quietUntil = 0L; sendState(true) }
    }

    /** Sends the position once a drag has ended. */
    fun commit() = userAction()

    private fun receive(m: JSONObject) {
        val payload = m.optJSONObject("payload") ?: return
        when (m.optString("event")) {
            "phx_reply" -> if (m.optString("topic") == topic) {
                online = payload.optString("status") == "ok"
                status = if (!online) "This room is closed or has expired."
                    else if (host) "Room open. Share the code." else if (matched) "Connected" else "Looking for the host…"
                // After a reconnect, give everyone a fresh minute and resync.
                members = members.mapValues { it.value.copy(seen = SystemClock.elapsedRealtime()) }
                if (online) { if (host) beat() else send("hello") }
            }
            "broadcast" -> {
                val body = payload.optJSONObject("payload") ?: return
                when (payload.optString("event")) {
                    // Answer a newcomer at once, so the member list does not wait for the next beat.
                    "hello" -> { if (matched) beat(); if (host) sendState() }
                    "state" -> apply(body)
                    "beat" -> {
                        val id = body.getString("from")
                        members = members + (id to Member(id, body.getString("name"),
                            body.getLong("joined"), SystemClock.elapsedRealtime()))
                    }
                    "chat" -> if (matched) {
                        val message = ChatMessage(++sent, body.getString("name"), body.getString("text").take(300), false)
                        messages = (messages + message).takeLast(100)
                        incoming = message
                    }
                    "react" -> if (matched) reaction = ++reactions to body.getString("kind")
                    "bye" -> drop(body.getString("from"))
                    "kick" -> if (body.getString("from") == hostId) {
                        if (body.getString("target") == me) finish("The host removed you.")
                        else members = members - body.getString("target")
                    }
                    "end" -> if (body.getString("from") == hostId) finish("The host ended the room.")
                }
            }
        }
    }

    private fun drop(id: String) {
        val gone = members[id] ?: return
        members = members - id
        note = "${gone.name} left"
        if (host && pauseOnLeave) player.pause()
        if (id == hostId) elect()
    }

    private fun prune() {
        if (!online) return
        val now = SystemClock.elapsedRealtime()
        members.values.filter { now - it.seen > 60_000 }.forEach { drop(it.id) }
    }

    /** Control passes to whoever has been in the room longest. */
    private fun elect() {
        hostId = ""
        val next = members.values.minByOrNull { it.joined }
        if (next == null || joined <= next.joined) {
            host = true; matched = true; awaiting = false; epoch++; note = "You are now the host"; sendState()
        }
    }

    fun chat(text: String) {
        val t = text.trim().take(300)
        if (t.isEmpty() || !online || !matched || over) return
        send("chat", JSONObject().put("name", name).put("text", t))
        messages = (messages + ChatMessage(++sent, name, t, true)).takeLast(100)
    }
    fun react(kind: String) {
        if (!online || !matched || over) return
        send("react", JSONObject().put("kind", kind))
        reaction = ++reactions to kind
    }
    fun editNote(text: String) { if (host) hostNote = text.take(200) }
    fun setControl(onlyHost: Boolean) { if (host && hostOnly != onlyHost) { hostOnly = onlyHost; sendState() } }
    fun start() { if (host) player.play() }
    fun remove(id: String) {
        if (!host) return
        send("kick", JSONObject().put("target", id)); members = members - id
    }
    fun end() { if (host) { send("end"); Together.endRoom(server, code); finish("Room ended.") } }
    private fun finish(why: String) { close(false); over = true; status = why }

    private fun apply(s: JSONObject) {
        if (switching) return
        val from = s.getString("from")
        if (s.getBoolean("host")) {
            val theirs = s.getInt("epoch")
            // Two hosts can exist after a dropout; the newer one wins.
            if (theirs < epoch || (host && theirs == epoch && me < from)) return
            host = false; hostId = from; epoch = theirs; hostOnly = s.getBoolean("hostOnly")
            hostNote = s.optString("note").take(200)
        } else if (hostOnly) return
        if (s.getBoolean("host")) {
            val hash = s.getString("hash")
            if (hostHash.isNotEmpty() && hash != hostHash) {
                hostHash = hash
                exact = false
                offsetMs = 0L
                needsOffset = false
                if (hash != file.hash) {
                    matched = false
                    awaiting = true
                    note = "The host changed the video"
                    status = note
                    Together.joinCode = code
                } else exact = true
            }
        }
        if (awaiting) {
            if (s.getString("hash") != file.hash) return
            awaiting = false
            if (Together.joinCode == code) Together.joinCode = null
        }
        if (!matched) {
            if (!s.optBoolean("host")) return
            val same = s.getString("hash") == file.hash && s.getLong("size") == file.size
            if (!same && ((exact && s.getString("hash") == hostHash) ||
                    abs(s.getLong("duration") - file.duration) > 60_000)) {
                status = "This is a different video. Leave and open the matching one."
                return
            }
            matched = true
            beat()
            needsOffset = !same
            exact = same
            hostHash = s.getString("hash")
        }
        val cmd = s.getBoolean("cmd")
        val theirRev = s.optInt("rev")
        // A heartbeat sent before the latest command must not undo it.
        if (!cmd && theirRev < rev) return
        rev = maxOf(rev, theirRev)
        if (cmd) note = "${s.getString("name")} changed playback"
        status = if (needsOffset) "Connected. Your version differs, adjust the offset." else "Connected"
        val playing = s.getBoolean("playing")
        val target = (s.getLong("pos") + offsetMs).coerceIn(0L, file.duration)
        val drift = target - player.currentPosition
        val limit = if (cmd || !playing) 400L else 1200L
        applying = true
        speed = s.getDouble("speed").toFloat()
        if (player.playWhenReady != playing) player.playWhenReady = playing
        if (abs(drift) > limit) player.seekTo(target)
        nudged = if (playing && abs(drift) in 250L..limit) speed * (if (drift > 0) 1.04f else 0.96f) else speed
        if (abs(player.playbackParameters.speed - nudged) > 0.001f) player.setPlaybackSpeed(nudged)
        applying = false
        setPlaying = playing
        setPosition = player.currentPosition
        quietUntil = SystemClock.elapsedRealtime() + 800
    }

    fun close(announce: Boolean = true) {
        if (closed) return
        if (announce) {
            send("bye")
            // A host leaving an empty room ends it.
            if (host && members.isEmpty()) Together.endRoom(server, code)
        }
        closed = true
        main.removeCallbacksAndMessages(null)
        player.removeListener(listener)
        player.setPlaybackSpeed(speed)
        socket?.close(1000, null)
    }
}
