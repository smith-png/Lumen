package com.example.data

import android.content.Context
import androidx.compose.runtime.*
import com.example.model.AudioItem
import com.example.model.MediaItem
import org.json.JSONArray
import org.json.JSONObject

fun MediaItem.key() = (if (this is AudioItem) "a" else "v") + id

/** Named lists of media keys, saved on the device. */
object Playlists {
    var all by mutableStateOf(mapOf<String, List<String>>())
        private set

    private fun prefs(context: Context) = context.getSharedPreferences("lumen_playlists", Context.MODE_PRIVATE)

    fun load(context: Context) {
        val json = runCatching { JSONObject(prefs(context).getString("all", "{}")!!) }.getOrNull() ?: return
        all = json.keys().asSequence().associateWith { name ->
            val list = json.getJSONArray(name)
            List(list.length()) { list.getString(it) }
        }
    }

    private fun save(context: Context, value: Map<String, List<String>>) {
        all = value
        val json = JSONObject()
        value.forEach { (name, keys) -> json.put(name, JSONArray(keys)) }
        prefs(context).edit().putString("all", json.toString()).apply()
    }

    fun add(context: Context, name: String, keys: List<String>) =
        save(context, all + (name to (all[name].orEmpty() + keys).distinct()))

    fun set(context: Context, name: String, keys: List<String>) = save(context, all + (name to keys))

    fun delete(context: Context, name: String) = save(context, all - name)
}
