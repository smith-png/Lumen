package com.example.playback

import android.content.Context

/**
 * Manual subtitle and audio delays for the media that is playing, saved per file.
 * Positive values mean "later". The playback service reads these on every frame.
 */
object SyncDelays {
    private const val PREFS = "lumen_sync"

    const val MAX_SUBTITLE_MS = 60_000L
    const val MAX_AUDIO_MS = 5_000L

    @Volatile
    var subtitleUs = 0L
        private set

    @Volatile
    var audioUs = 0L
        private set

    private var mediaId: String? = null

    fun load(context: Context, id: String?) {
        mediaId = id
        subtitleUs = read(context, "s_", id) * 1_000L
        audioUs = read(context, "a_", id) * 1_000L
    }

    /** Forgets every saved delay. */
    fun clearAll(context: Context) {
        subtitleUs = 0L
        audioUs = 0L
        prefs(context).edit().clear().apply()
    }

    fun setSubtitleMs(context: Context, ms: Long) {
        val value = ms.coerceIn(-MAX_SUBTITLE_MS, MAX_SUBTITLE_MS)
        subtitleUs = value * 1_000L
        save(context, "s_", value)
    }

    fun setAudioMs(context: Context, ms: Long) {
        val value = ms.coerceIn(-MAX_AUDIO_MS, MAX_AUDIO_MS)
        audioUs = value * 1_000L
        save(context, "a_", value)
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun read(context: Context, prefix: String, id: String?): Long =
        if (id == null) 0L else prefs(context).getLong(prefix + id, 0L)

    private fun save(context: Context, prefix: String, value: Long) {
        val id = mediaId ?: return
        prefs(context).edit().apply {
            if (value == 0L) remove(prefix + id) else putLong(prefix + id, value)
        }.apply()
    }
}
