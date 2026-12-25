package com.example.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class SubtitleColor(val label: String, val argb: Long) {
    CREAM("Cream", 0xFFF6EDE3),
    WHITE("White", 0xFFFFFFFF),
    YELLOW("Yellow", 0xFFFFE45C),
    CYAN("Cyan", 0xFF7FE7FF),
}

enum class SubtitleBackground(val label: String, val alpha: Float) {
    NONE("None", 0f),
    SOFT("Soft", 0.5f),
    SOLID("Solid", 0.84f),
}

/** Player settings, kept across restarts. Screens read these as Compose state. */
object PlayerPrefs {
    private var prefs: SharedPreferences? = null

    var subtitlePosition by mutableStateOf(6)
        private set
    var subtitleScale by mutableStateOf(1f)
        private set
    var subtitleColor by mutableStateOf(SubtitleColor.CREAM)
        private set
    var subtitleBackground by mutableStateOf(SubtitleBackground.SOLID)
        private set

    var resumePlayback by mutableStateOf(true)
        private set
    var autoPlayNext by mutableStateOf(true)
        private set
    var rememberSpeed by mutableStateOf(true)
        private set
    var swipeBrightnessVolume by mutableStateOf(true)
        private set
    var swipeSeek by mutableStateOf(true)
        private set
    var pinchZoom by mutableStateOf(true)
        private set
    var holdForSpeed by mutableStateOf(true)
        private set
    var backgroundAudio by mutableStateOf(false)
        private set

    var captionsOn by mutableStateOf(true)
        private set
    var captionBold by mutableStateOf(false)
        private set
    var captionShadow by mutableStateOf(false)
        private set
    var captionLanguage by mutableStateOf("Auto")
        private set
    var seekStep by mutableStateOf(10)
        private set
    var holdSpeed by mutableStateOf(2f)
        private set
    var decoder by mutableStateOf("Auto")
        private set
    var speed by mutableStateOf(1f)
        private set
    var aspect by mutableStateOf("")
        private set
    var landscapeLock by mutableStateOf(false)
        private set

    fun load(context: Context) {
        val p = context.getSharedPreferences("lumen_player", Context.MODE_PRIVATE)
        prefs = p
        subtitlePosition = p.getInt("sub_position", 6)
        subtitleScale = p.getFloat("sub_scale", 1f)
        subtitleColor = SubtitleColor.entries
            .firstOrNull { it.name == p.getString("sub_color", null) } ?: SubtitleColor.CREAM
        subtitleBackground = SubtitleBackground.entries
            .firstOrNull { it.name == p.getString("sub_background", null) } ?: SubtitleBackground.SOLID
        resumePlayback = p.getBoolean("resume", true)
        autoPlayNext = p.getBoolean("auto_next", true)
        rememberSpeed = p.getBoolean("remember_speed", true)
        swipeBrightnessVolume = p.getBoolean("swipe_levels", true)
        swipeSeek = p.getBoolean("swipe_seek", true)
        pinchZoom = p.getBoolean("pinch_zoom", true)
        holdForSpeed = p.getBoolean("hold_speed", true)
        backgroundAudio = p.getBoolean("background_audio", false)
        skipSilence = p.getBoolean("skip_silence", false)
        voiceBoost = p.getBoolean("voice_boost", false)
        captionsOn = p.getBoolean("cap_on", true)
        captionBold = p.getBoolean("cap_bold", false)
        captionShadow = p.getBoolean("cap_shadow", false)
        captionLanguage = p.getString("cap_lang", "Auto")?.takeIf { it == "English" || it == "Hindi" } ?: "Auto"
        seekStep = p.getInt("seek_step", 10)
        holdSpeed = p.getFloat("hold_rate", 2f)
        decoder = p.getString("decoder", "Auto") ?: "Auto"
        speed = p.getFloat("speed", 1f)
        aspect = p.getString("aspect", "") ?: ""
        landscapeLock = p.getBoolean("landscape_lock", false)
    }

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        prefs?.edit()?.apply(block)?.apply()
    }

    fun updateSubtitlePosition(value: Int) {
        subtitlePosition = value.coerceIn(0, 45)
        edit { putInt("sub_position", subtitlePosition) }
    }

    fun updateSubtitleScale(value: Float) {
        subtitleScale = value.coerceIn(0.7f, 2.2f)
        edit { putFloat("sub_scale", subtitleScale) }
    }

    fun updateSubtitleColor(value: SubtitleColor) {
        subtitleColor = value
        edit { putString("sub_color", value.name) }
    }

    fun updateSubtitleBackground(value: SubtitleBackground) {
        subtitleBackground = value
        edit { putString("sub_background", value.name) }
    }

    fun updateResumePlayback(value: Boolean) {
        resumePlayback = value
        edit { putBoolean("resume", value) }
    }

    fun updateAutoPlayNext(value: Boolean) {
        autoPlayNext = value
        edit { putBoolean("auto_next", value) }
    }

    fun updateRememberSpeed(value: Boolean) {
        rememberSpeed = value
        edit { putBoolean("remember_speed", value) }
    }

    fun updateSwipeBrightnessVolume(value: Boolean) {
        swipeBrightnessVolume = value
        edit { putBoolean("swipe_levels", value) }
    }

    fun updateSwipeSeek(value: Boolean) {
        swipeSeek = value
        edit { putBoolean("swipe_seek", value) }
    }

    fun updatePinchZoom(value: Boolean) {
        pinchZoom = value
        edit { putBoolean("pinch_zoom", value) }
    }

    fun updateHoldForSpeed(value: Boolean) {
        holdForSpeed = value
        edit { putBoolean("hold_speed", value) }
    }

    fun updateBackgroundAudio(value: Boolean) {
        backgroundAudio = value
        edit { putBoolean("background_audio", value) }
    }

    var skipSilence by mutableStateOf(false)
        private set
    fun updateSkipSilence(v: Boolean) { skipSilence = v; edit { putBoolean("skip_silence", v) } }
    var voiceBoost by mutableStateOf(false)
        private set
    fun updateVoiceBoost(v: Boolean) { voiceBoost = v; edit { putBoolean("voice_boost", v) } }
    fun updateCaptionsOn(v: Boolean) { captionsOn = v; edit { putBoolean("cap_on", v) } }
    fun updateCaptionBold(v: Boolean) { captionBold = v; edit { putBoolean("cap_bold", v) } }
    fun updateCaptionShadow(v: Boolean) { captionShadow = v; edit { putBoolean("cap_shadow", v) } }
    fun updateCaptionLanguage(v: String) { captionLanguage = v; edit { putString("cap_lang", v) } }
    fun updateSeekStep(v: Int) { seekStep = v; edit { putInt("seek_step", v) } }
    fun updateHoldRate(v: Float) { holdSpeed = v; edit { putFloat("hold_rate", v) } }

    fun resetAll(context: Context) {
        prefs?.edit()?.clear()?.apply()
        load(context)
    }

    fun updateDecoder(value: String) {
        decoder = value
        edit { putString("decoder", value) }
    }

    fun updateSpeed(value: Float) {
        speed = value
        edit { putFloat("speed", value) }
    }

    fun updateAspect(value: String) {
        aspect = value
        edit { putString("aspect", value) }
    }

    fun updateLandscapeLock(value: Boolean) {
        landscapeLock = value
        edit { putBoolean("landscape_lock", value) }
    }
}
