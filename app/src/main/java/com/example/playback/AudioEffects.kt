package com.example.playback

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.LoudnessEnhancer
import androidx.compose.runtime.*

/** Volume boost on the player's audio session, and Lumen's own equaliser ([EqualizerProcessor]). */
object AudioEffects {
    val bandHz = listOf(60, 230, 910, 3600, 14000)
    const val MAX_LEVEL = 1200 // millibels either way

    /** Levels in millibels, one per band in [bandHz]. */
    val presets = listOf(
        "Flat" to listOf(0, 0, 0, 0, 0),
        "Bass" to listOf(600, 400, 0, 0, 0),
        "Vocal" to listOf(-200, 0, 400, 300, 0),
        "Treble" to listOf(0, 0, 0, 400, 600),
        "Rock" to listOf(400, 200, -100, 200, 400),
        "Pop" to listOf(-100, 200, 400, 200, -100),
    )

    var boost by mutableStateOf(0) // millibels, 0..600 (about 200%)
        private set
    var eqOn by mutableStateOf(false)
        private set
    var levels by mutableStateOf(List(bandHz.size) { 0 })
        private set
    var booster by mutableStateOf<LoudnessEnhancer?>(null)
        private set

    /** Read by the audio thread; null while the equaliser is off. */
    @Volatile
    var activeGains: FloatArray? = null
        private set
    private var prefs: SharedPreferences? = null

    fun load(context: Context) {
        val p = context.getSharedPreferences("lumen_effects", Context.MODE_PRIVATE)
        prefs = p
        boost = p.getInt("boost", 0)
        eqOn = p.getBoolean("eq_on", false)
        val saved = p.getString("levels", "").orEmpty().split(",").mapNotNull { it.toIntOrNull() }
        levels = if (saved.size == bandHz.size) saved else List(bandHz.size) { 0 }
        apply()
    }

    fun attach(context: Context, session: Int) {
        release()
        load(context)
        if (session == 0) return
        booster = runCatching { LoudnessEnhancer(session) }.getOrNull()
        apply()
    }

    private fun apply() {
        activeGains = if (eqOn) FloatArray(levels.size) { levels[it] / 100f } else null
        runCatching {
            booster?.setTargetGain(boost)
            booster?.enabled = boost > 0
        }
    }

    private fun save() {
        apply()
        prefs?.edit()?.putInt("boost", boost)?.putBoolean("eq_on", eqOn)
            ?.putString("levels", levels.joinToString(","))?.apply()
    }

    fun updateBoost(value: Int) { boost = value.coerceIn(0, 600); save() }
    fun updateEqOn(value: Boolean) { eqOn = value; save() }
    fun updateLevel(band: Int, value: Int) {
        levels = levels.toMutableList().also { it[band] = value.coerceIn(-MAX_LEVEL, MAX_LEVEL) }
        save()
    }

    fun usePreset(values: List<Int>) {
        levels = values
        eqOn = true
        save()
    }

    fun reset() {
        boost = 0
        eqOn = false
        levels = List(bandHz.size) { 0 }
        save()
    }

    fun release() {
        runCatching { booster?.release() }
        booster = null
    }
}
