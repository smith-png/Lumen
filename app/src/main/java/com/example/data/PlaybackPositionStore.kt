package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.lumenPlaybackDataStore by preferencesDataStore(name = "lumen_playback_positions")

class PlaybackPositionStore(private val context: Context) {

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
                val nearStart = positionMs < RESUME_MIN_THRESHOLD_MS
                val nearEnd = durationMs > 0L && positionMs >= (durationMs - RESUME_END_CLEAR_MS)
                if (nearStart || nearEnd) {
                    prefs.remove(key)
                } else {
                    prefs[key] = positionMs
                }
            }
        }
    }

    suspend fun clearPosition(mediaId: Long) {
        val key = longPreferencesKey("pos_$mediaId")
        runCatching {
            context.lumenPlaybackDataStore.edit { prefs ->
                prefs.remove(key)
            }
        }
    }

    companion object {
        const val RESUME_MIN_THRESHOLD_MS = 3_000L
        const val RESUME_END_CLEAR_MS = 3_000L
    }
}
