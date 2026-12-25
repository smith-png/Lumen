package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.lumenPlaybackDataStore by preferencesDataStore(name = "lumen_playback_positions")

data class WatchState(val positionMs: Long, val playedAt: Long)

class PlaybackPositionStore(private val context: Context) {

    /** Saved position and last-played time for every partly watched item. */
    val progress = context.lumenPlaybackDataStore.data.map { prefs ->
        prefs.asMap().entries.mapNotNull { (key, value) ->
            val id = key.name.removePrefix("pos_").toLongOrNull()
            if (!key.name.startsWith("pos_") || id == null) null
            else id to WatchState(value as Long, prefs[longPreferencesKey("at_$id")] ?: 0L)
        }.toMap()
    }

    /** Videos played at least 90% of the way, kept after the resume point is cleared. */
    val watched = context.lumenPlaybackDataStore.data.map { prefs ->
        prefs.asMap().keys.mapNotNull { it.name.removePrefix("done_").takeIf { _ -> it.name.startsWith("done_") }?.toLongOrNull() }.toSet()
    }

    suspend fun export(): org.json.JSONObject {
        val json = org.json.JSONObject()
        context.lumenPlaybackDataStore.data.first().asMap().forEach { (key, value) -> json.put(key.name, value) }
        return json
    }

    suspend fun restore(json: org.json.JSONObject) {
        context.lumenPlaybackDataStore.edit { prefs ->
            json.keys().forEach { name ->
                if (name.startsWith("done_")) prefs[booleanPreferencesKey(name)] = json.getBoolean(name)
                else prefs[longPreferencesKey(name)] = json.getLong(name)
            }
        }
    }

    suspend fun getSavedPosition(mediaId: Long): Long {
        val key = longPreferencesKey("pos_$mediaId")
        return runCatching {
            context.lumenPlaybackDataStore.data
                .map { prefs -> prefs[key] ?: 0L }
                .first()
        }.getOrDefault(0L)
    }

    suspend fun savePosition(mediaId: Long, positionMs: Long, durationMs: Long) {
        val key = longPreferencesKey("pos_$mediaId")
        runCatching {
            context.lumenPlaybackDataStore.edit { prefs ->
                if (durationMs > 0L && positionMs >= durationMs * 9 / 10) {
                    prefs[booleanPreferencesKey("done_$mediaId")] = true
                }
                val nearStart = positionMs < RESUME_MIN_THRESHOLD_MS
                val nearEnd = durationMs > 0L && positionMs >= (durationMs - RESUME_END_CLEAR_MS)
                if (nearStart || nearEnd) {
                    prefs.remove(key)
                    prefs.remove(longPreferencesKey("at_$mediaId"))
                } else {
                    prefs[key] = positionMs
                    prefs[longPreferencesKey("at_$mediaId")] = System.currentTimeMillis()
                }
            }
        }
    }

    suspend fun clearAll() {
        runCatching { context.lumenPlaybackDataStore.edit { it.clear() } }
        com.example.playback.ResumeWidget.refresh(context)
    }

    suspend fun clearPosition(mediaId: Long) {
        val key = longPreferencesKey("pos_$mediaId")
        runCatching {
            context.lumenPlaybackDataStore.edit { prefs ->
                prefs.remove(key)
                prefs.remove(longPreferencesKey("at_$mediaId"))
            }
        }
        com.example.playback.ResumeWidget.refresh(context)
    }

    companion object {
        const val RESUME_MIN_THRESHOLD_MS = 3_000L
        const val RESUME_END_CLEAR_MS = 3_000L
    }
}
