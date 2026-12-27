package com.example.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/** Settings, playlists, bookmarks and watch history in one JSON file. */
object Backup {
    private val files = listOf(
        "lumen_player", "lumen_appearance", "lumen_effects", "lumen_playlists",
        "lumen_bookmarks", "lumen_folders", "lumen_time", "lumen_presets",
        "lumen_games", "lumen_home", "library_layouts", "lumen_alarms", "lumen_wellbeing",
        "lumen_notes",
    )

    suspend fun write(context: Context, uri: Uri): Boolean = runCatching {
        val root = JSONObject()
        files.forEach { name ->
            val saved = JSONObject()
            context.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (key, value) ->
                val type = when (value) {
                    is Boolean -> "b"
                    is Int -> "i"
                    is Long -> "l"
                    is Float -> "f"
                    is Set<*> -> "set"
                    else -> "s"
                }
                val stored: Any? = if (value is Set<*>) JSONArray(value.toList()) else value
                saved.put(key, JSONArray().put(type).put(stored))
            }
            root.put(name, saved)
        }
        root.put("history", PlaybackPositionStore(context).export())
        root.put("notes", com.example.notes.NoteStore.export(context))
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(root.toString().toByteArray()) }
        true
    }.getOrDefault(false)

    suspend fun read(context: Context, uri: Uri): Boolean = runCatching {
        val text = context.contentResolver.openInputStream(uri)!!.use { it.reader().readText() }
        val root = JSONObject(text)
        require(root.has("history"))
        // Stop the current alarms first, so none that the backup replaces can still ring.
        if (root.has("lumen_alarms")) com.example.timer.Alarms.cancelAll(context)
        files.forEach { name ->
            val saved = root.optJSONObject(name) ?: return@forEach
            val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
            saved.keys().forEach { key ->
                val pair = saved.getJSONArray(key)
                when (pair.getString(0)) {
                    "b" -> editor.putBoolean(key, pair.getBoolean(1))
                    "i" -> editor.putInt(key, pair.getInt(1))
                    "l" -> editor.putLong(key, pair.getLong(1))
                    "f" -> editor.putFloat(key, pair.getDouble(1).toFloat())
                    "set" -> {
                        val array = pair.getJSONArray(1)
                        editor.putStringSet(key, List(array.length()) { array.getString(it) }.toSet())
                    }
                    else -> editor.putString(key, pair.getString(1))
                }
            }
            editor.commit()
        }
        PlaybackPositionStore(context).restore(root.getJSONObject("history"))
        root.optJSONObject("notes")?.let { com.example.notes.NoteStore.restore(context, it) }
        com.example.ui.theme.AccentStore.load(context)
        com.example.data.PlayerPrefs.load(context)
        com.example.timer.Alarms.restore(context)
        Playlists.load(context)
        com.example.timer.TimerPrefs.load(context)
        com.example.timer.Presets.load(context)
        com.example.wellbeing.Wellbeing.prune(context)
        true
    }.getOrDefault(false)
}
