package com.example.together

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.BuildConfig
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import kotlin.coroutines.resume

/** Watch together state shared by the player, the library and join links. */
object Together {
    val available get() = BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_KEY.isNotBlank()
    var room by mutableStateOf<WatchRoom?>(null)
    var panel by mutableStateOf(false)
    /** Media id that should get a new room once it is playing. */
    var startFor by mutableStateOf<String?>(null)
    /** Media id and room code to join once it is playing. */
    var joinWith by mutableStateOf<Pair<String, String>?>(null)
    /** Non-null shows the join dialog; empty asks for the code. */
    var joinCode by mutableStateOf<String?>(null)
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

    /** Adds a new room to the link log on the Lumen site. A failure never affects the room. */
    fun record(code: String) {
        val request = Request.Builder().url(BuildConfig.SUPABASE_URL.trimEnd('/') + "/rest/v1/watch_links")
            .header("apikey", BuildConfig.SUPABASE_KEY)
            .post(JSONObject().put("code", code).toString().toRequestBody("application/json".toMediaType()))
            .build()
        OkHttpClient().newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: java.io.IOException) = Unit
            override fun onResponse(call: Call, response: Response) = response.close()
        })
    }

    fun newCode() = (1..6).map { "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".random() }.joinToString("")
    fun link(code: String) = "https://lumen-web-zeta.vercel.app/watch/?room=$code"
    internal fun socketUrl() = BuildConfig.SUPABASE_URL.trimEnd('/') +
        "/realtime/v1/websocket?vsn=1.0.0&apikey=" + BuildConfig.SUPABASE_KEY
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
                socket = client.newWebSocket(Request.Builder().url(Together.socketUrl()).build(), object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        val config = JSONObject().put("broadcast", JSONObject().put("self", false))
                        webSocket.send(message("phx_join", JSONObject().put("config", config)))
                    }
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        val m = JSONObject(text)
                        val payload = m.optJSONObject("payload") ?: return
                        if (m.optString("event") == "phx_reply") {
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
