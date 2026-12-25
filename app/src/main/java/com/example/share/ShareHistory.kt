package com.example.share

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

internal data class HistoryEntry(
    val time: Long,
    val sending: Boolean,
    val peer: String,
    val count: Int,
    val total: Long,
    val complete: Boolean,
    val files: List<SharedFile>,
)

/** The last 30 transfers on this device. */
internal object ShareHistory {
    private fun prefs(context: Context) = context.getSharedPreferences("lumen_share_history", Context.MODE_PRIVATE)

    private fun stored(context: Context): JSONArray =
        runCatching { JSONArray(prefs(context).getString("list", "[]")) }.getOrDefault(JSONArray())

    fun record(context: Context, session: Session, complete: Boolean) {
        if (session.count == 0) return
        val files = JSONArray(
            session.received.map {
                JSONObject().put("uri", it.uri.toString()).put("name", it.name).put("size", it.size).put("mime", it.mime)
            },
        )
        val entry = JSONObject()
            .put("time", System.currentTimeMillis()).put("sending", session.sending).put("peer", session.peer)
            .put("count", session.count).put("total", session.total).put("complete", complete).put("files", files)
        val old = stored(context)
        val all = listOf(entry) + (0 until old.length()).map { old.getJSONObject(it) }
        prefs(context).edit().putString("list", JSONArray(all.take(30)).toString()).apply()
    }

    fun list(context: Context): List<HistoryEntry> = runCatching {
        val all = stored(context)
        (0 until all.length()).map { index ->
            val entry = all.getJSONObject(index)
            val files = entry.getJSONArray("files")
            HistoryEntry(
                entry.getLong("time"), entry.getBoolean("sending"), entry.getString("peer"),
                entry.getInt("count"), entry.getLong("total"), entry.getBoolean("complete"),
                (0 until files.length()).map {
                    val file = files.getJSONObject(it)
                    SharedFile(Uri.parse(file.getString("uri")), file.getString("name"), file.getLong("size"), file.getString("mime"))
                },
            )
        }
    }.getOrDefault(emptyList())

    fun clear(context: Context) {
        prefs(context).edit().remove("list").apply()
    }
}
