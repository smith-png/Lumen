package com.example.together

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import kotlin.coroutines.resume

/** Watch together state shared by the player, the library and join links. */
object Together {
    /** The server picked in Settings, used to host and to join by code. */
    var chosen by mutableStateOf(Server.DEFAULT)
        private set
    /** The server in use now. A room link can point it elsewhere without changing [chosen]. */
    var current by mutableStateOf(Server.DEFAULT)
        private set
    /** Accepted passwords, one per server. Kept in their own file, which backups leave out. */
    private val passwords = mutableStateMapOf<String, String>()

    private fun slot(server: Server) = if (server.ref.isEmpty()) "password" else "password:${server.ref}"
    private fun passwordFor(server: Server) = passwords[slot(server)].orEmpty()
    private fun ready(server: Server) = server.url.isNotBlank() && passwordFor(server).isNotEmpty()

    val unlocked get() = passwordFor(current).isNotEmpty()
    val chosenUnlocked get() = passwordFor(chosen).isNotEmpty()
    val available get() = ready(chosen) || ready(current)

    private fun prefs(context: Context) = context.getSharedPreferences("lumen_together", Context.MODE_PRIVATE)

    fun load(context: Context) {
        val saved = prefs(context)
        saved.all.forEach { (name, value) -> if (name.startsWith("password") && value is String) passwords[name] = value }
        chosen = Server.of(saved.getString("ref", "").orEmpty(), saved.getString("key", "").orEmpty()) ?: Server.DEFAULT
        current = chosen
    }

    fun choose(context: Context, server: Server) {
        if (server != chosen) leave()
        chosen = server
        current = server
        prefs(context).edit().putString("ref", server.ref).putString("key", server.key).apply()
    }

    fun useChosen() { current = chosen }

    /** Opens the join dialog to type a code on the chosen server. */
    fun askCode() {
        useChosen()
        joinCode = ""
    }

    /** Switches to the server a link names. False if the link is broken. */
    fun useLink(link: String): Boolean {
        current = Server.fromLink(link) ?: return false
        return true
    }

    /** True if the server answers and has the setup SQL. */
    suspend fun test(server: Server): Boolean =
        rpc(server, "check_watch_password", JSONObject().put("pass", "")) == "false"

    /** True if accepted, false if wrong, null if it could not be checked. */
    suspend fun unlock(context: Context, pass: String): Boolean? {
        val server = current
        val answer = rpc(server, "check_watch_password", JSONObject().put("pass", pass)) ?: return null
        if (answer != "true") return false
        passwords[slot(server)] = pass
        prefs(context).edit().putString(slot(server), pass).apply()
        return true
    }

    /** Forgets the password of the server in use. */
    fun lock(context: Context) {
        leave()
        startFor = null
        joinWith = null
        passwords.remove(slot(current))
        prefs(context).edit().remove(slot(current)).apply()
    }

    /** "ok", "wrong" or "taken"; null if the server could not be reached. Also logs the room. */
    suspend fun createRoom(code: String, creator: String): String? {
        val server = current
        val body = JSONObject().put("pass", passwordFor(server)).put("room_code", code).put("creator", creator)
        return rpc(server, "create_watch_room", body)?.trim('"')
    }

    /** Keeps the log entry marked active. */
    fun touchRoom(server: Server, code: String) = report(server, "touch_watch_room", code)

    fun endRoom(server: Server, code: String) = report(server, "end_watch_room", code)

    private fun request(server: Server, name: String, body: JSONObject) =
        Request.Builder().url(server.url + "/rest/v1/rpc/" + name)
            .header("apikey", server.key)
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

    /** Fire and forget: a failure never affects the room. */
    private fun report(server: Server, name: String, code: String) {
        val body = JSONObject().put("pass", passwordFor(server)).put("room_code", code)
        OkHttpClient().newCall(request(server, name, body)).enqueue(object : Callback {
            override fun onFailure(call: Call, e: java.io.IOException) = Unit
            override fun onResponse(call: Call, response: Response) = response.close()
        })
    }

    private suspend fun rpc(server: Server, name: String, body: JSONObject): String? = withContext(Dispatchers.IO) {
        runCatching {
            OkHttpClient().newCall(request(server, name, body)).execute()
                .use { if (it.isSuccessful) it.body?.string()?.trim() else null }
        }.getOrNull()
    }

    var room by mutableStateOf<WatchRoom?>(null)
    var panel by mutableStateOf(false)
    /** Media id that should get a new room once it is playing. */
    var startFor by mutableStateOf<String?>(null)
    /** Media id and room code to join once it is playing. */
    var joinWith by mutableStateOf<Pair<String, String>?>(null)
    /** Non-null shows the join dialog; empty asks for the code. */
    var joinCode by mutableStateOf<String?>(null)
    var passwordChanged by mutableStateOf(false)
    /** Height kept for the video above a portrait chat; 0 when the chat is not docked. */
    var dockPx by mutableIntStateOf(0)
    var scrubbing = false
    var blockedTick by mutableIntStateOf(0)
        private set
    var blockedAt = 0L
        private set
    val locked get() = room?.let { !it.over && !it.host && it.hostOnly } == true

    /** True, and shows the hint, when only the host may control playback. */
    fun blocked(): Boolean {
        if (!locked) return false
        blockedAt = android.os.SystemClock.elapsedRealtime()
        blockedTick++
        return true
    }

    fun leave() {
        room?.close()
        room = null
        panel = false
    }

    fun newCode() = (1..6).map { "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".random() }.joinToString("")
    fun link(code: String, server: Server) = "https://lumen-web-zeta.vercel.app/watch/?room=$code" +
        if (server.ref.isEmpty()) "" else "#ref=${server.ref}&key=${server.key}"
    internal fun socketUrl(server: Server) =
        server.url + "/realtime/v1/websocket?vsn=1.0.0&apikey=" + server.key
}

/** What a room's host shows before anyone joins. */
data class RoomInfo(val file: FileId, val host: String, val note: String)

/** Asks a room's host which file is playing, without joining. */
suspend fun peekRoom(code: String): RoomInfo? {
    val client = OkHttpClient()
    var socket: WebSocket? = null
    val topic = "realtime:watch-$code"
    fun message(event: String, payload: JSONObject) = JSONObject().put("topic", topic)
        .put("event", event).put("payload", payload).put("ref", "1").toString()
    try {
        return withTimeoutOrNull(8000) {
            suspendCancellableCoroutine { result ->
                socket = client.newWebSocket(Request.Builder().url(Together.socketUrl(Together.current)).build(), object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        val config = JSONObject().put("broadcast", JSONObject().put("self", false)).put("private", true)
                        webSocket.send(message("phx_join", JSONObject().put("config", config)))
                    }
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        val m = JSONObject(text)
                        val payload = m.optJSONObject("payload") ?: return
                        if (m.optString("event") == "phx_reply") {
                            if (payload.optString("status") != "ok") {
                                if (result.isActive) result.resume(null)
                                return
                            }
                            val hello = JSONObject().put("from", UUID.randomUUID().toString())
                            webSocket.send(message("broadcast", JSONObject().put("type", "broadcast")
                                .put("event", "hello").put("payload", hello)))
                        } else if (payload.optString("event") == "state") {
                            val s = payload.optJSONObject("payload") ?: return
                            if (s.optBoolean("host") && result.isActive) {
                                result.resume(RoomInfo(
                                    FileId(s.getLong("size"), s.getLong("duration"), s.getString("hash")),
                                    s.optString("name").take(40), s.optString("note").take(200),
                                ))
                            }
                        }
                    }
                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        if (result.isActive) result.resume(null)
                    }
                })
            }
        }
    } finally {
        socket?.cancel()
    }
}
