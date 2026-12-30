package com.example.share

import androidx.compose.runtime.mutableIntStateOf
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CompletableDeferred

enum class Phase { IDLE, STARTING, SHOWING_CODE, CONNECTING, ASKING, AWAITING, TRANSFER, DONE, FAILED }

data class Session(
    val phase: Phase = Phase.IDLE,
    val sending: Boolean = false,
    val peer: String = "",
    val code: String = "",
    val count: Int = 0,
    val total: Long = 0,
    val moved: Long = 0,
    val speed: Long = 0, // bytes per second
    val current: String = "",
    val band: String = "",
    val wifiCode: String = "", // set when Lumen's own hotspot serves a browser
    val wifiName: String = "",
    val wifiPassword: String = "",
    val message: String = "",
    val received: List<SharedFile> = emptyList(),
    val offered: List<Pair<String, Long>> = emptyList(), // names and sizes awaiting an answer
    val delivered: Set<Int> = emptySet(), // files a browser has downloaded, in any order
) {
    val active get() = phase != Phase.IDLE && phase != Phase.DONE && phase != Phase.FAILED
}

/** What the Share page shows. The service writes it. */
object ShareState {
    var session by mutableStateOf(Session())
    var picked by mutableStateOf(listOf<SharedFile>())
    internal var answer: CompletableDeferred<Boolean>? = null

    fun add(context: Context, uris: List<Uri>) {
        val known = picked.map { it.uri }.toSet()
        // Keeps picked files readable after the Share page closes.
        uris.forEach {
            runCatching { context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        picked = picked + uris.distinct().filter { it !in known }.mapNotNull { describe(context, it) }
    }

    fun release(context: Context, files: List<SharedFile>) {
        files.forEach {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(it.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    fun answer(accept: Boolean) {
        answer?.complete(accept)
    }
}

object ShareName {
    private fun prefs(context: Context) = context.getSharedPreferences("lumen_share", Context.MODE_PRIVATE)

    private fun deviceName(context: Context): String =
        Settings.Global.getString(context.contentResolver, "device_name")?.takeIf { it.isNotBlank() }
            ?: Build.MODEL

    // Bumped on every change, so screens showing the name redraw.
    private var revision by mutableIntStateOf(0)

    fun saved(context: Context): String {
        revision
        return prefs(context).getString("name", "") ?: ""
    }

    fun get(context: Context): String = saved(context).trim().ifEmpty { deviceName(context) }.take(40)

    fun set(context: Context, name: String) {
        prefs(context).edit().putString("name", name.take(40)).apply()
        revision++
    }
}
