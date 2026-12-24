package com.example.playback

import android.content.Context
import android.content.SharedPreferences
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import androidx.compose.runtime.*

/** Volume boost and equaliser on the player's audio session. Unsupported effects stay null. */
object AudioEffects {
    var boost by mutableStateOf(0) // millibels, 0..600 (about 200%)
        private set
    var eqOn by mutableStateOf(false)
        private set
    var levels by mutableStateOf(listOf<Int>()) // millibels per band
        private set
    var equalizer by mutableStateOf<Equalizer?>(null)
        private set
    var booster by mutableStateOf<LoudnessEnhancer?>(null)
        private set
    private var prefs: SharedPreferences? = null

    fun attach(context: Context, session: Int) {
        release()
        if (session == 0) return
        val p = context.getSharedPreferences("lumen_effects", Context.MODE_PRIVATE)
        prefs = p
        boost = p.getInt("boost", 0)
        eqOn = p.getBoolean("eq_on", false)
        booster = runCatching { LoudnessEnhancer(session) }.getOrNull()
        equalizer = runCatching { Equalizer(0, session) }.getOrNull()
        val bands = equalizer?.numberOfBands?.toInt() ?: 0
        val saved = p.getString("levels", "").orEmpty().split(",").mapNotNull { it.toIntOrNull() }
        levels = if (saved.size == bands) saved else List(bands) { 0 }
        apply()
    }

    private fun apply() {
        runCatching {
            booster?.setTargetGain(boost)
            booster?.enabled = boost > 0
        }
        runCatching {
            val eq = equalizer ?: return
            levels.forEachIndexed { i, level -> eq.setBandLevel(i.toShort(), level.toShort()) }
            eq.enabled = eqOn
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
        levels = levels.toMutableList().also { it[band] = value }
        save()
    }

    fun usePreset(index: Int) {
        val eq = equalizer ?: return
        runCatching {
            eq.usePreset(index.toShort())
            levels = List(levels.size) { eq.getBandLevel(it.toShort()).toInt() }
            eqOn = true
        }
        save()
    }

    fun reset() {
        boost = 0
        eqOn = false
        levels = List(levels.size) { 0 }
        save()
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { booster?.release() }
        equalizer = null
        booster = null
    }
}
