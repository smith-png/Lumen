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
        val order = runCatching { JSONArray(prefs(context).getString("order", "[]")) }.getOrNull()
        val saved = List(order?.length() ?: 0) { order!!.getString(it) }.filter { json.has(it) }
        all = (saved + json.keys().asSequence().toList()).distinct().associateWith { name ->
            val list = json.getJSONArray(name)
            List(list.length()) { list.getString(it) }
        }
    }

    private fun save(context: Context, value: Map<String, List<String>>) {
        all = value
        val json = JSONObject()
        value.forEach { (name, keys) -> json.put(name, JSONArray(keys)) }
        prefs(context).edit()
            .putString("all", json.toString())
            .putString("order", JSONArray(value.keys.toList()).toString())
            .apply()
    }

    fun add(context: Context, name: String, keys: List<String>) =
        save(context, all + (name to (all[name].orEmpty() + keys).distinct()))

    fun set(context: Context, name: String, keys: List<String>) = save(context, all + (name to keys))

    fun delete(context: Context, name: String) = save(context, all - name)

    fun deleteAll(context: Context, names: Set<String>) = save(context, all - names)

    fun create(context: Context, name: String) {
        if (name !in all) save(context, all + (name to emptyList()))
    }

    /** False if another playlist already has the new name. */
    fun rename(context: Context, old: String, new: String): Boolean {
        if (new == old) return true
        if (new in all) return false
        save(context, all.entries.associate { (if (it.key == old) new else it.key) to it.value })
        return true
    }

    fun move(context: Context, from: Int, to: Int) {
        val names = all.keys.toMutableList()
        if (from !in names.indices || to !in names.indices) return
        names.add(to, names.removeAt(from))
        save(context, names.associateWith { all.getValue(it) })
    }
}
