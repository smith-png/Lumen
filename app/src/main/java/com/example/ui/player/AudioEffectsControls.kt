package com.example.ui.player

import com.example.ui.components.LumenChip
import com.example.ui.components.PillAction
import com.example.ui.components.LineSlider
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.playback.AudioEffects
import kotlin.math.roundToInt

@Composable
fun AudioEffectsControls(modifier: Modifier = Modifier) {
    val booster = AudioEffects.booster
    val eq = AudioEffects.equalizer
    Column(modifier.fillMaxWidth()) {
        if (booster == null && eq == null) {
            Text("Play something to set volume boost and the equaliser.",
                style = MaterialTheme.typography.labelMedium)
            return@Column
        }
        if (booster != null) {
            Text("Volume boost: ${100 + AudioEffects.boost / 6}%", style = MaterialTheme.typography.titleMedium)
            LineSlider(
                value = AudioEffects.boost.toFloat(),
                onValueChange = { AudioEffects.updateBoost(it.roundToInt()) },
                valueRange = 0f..600f,
            )
        }
        if (eq != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Equaliser", style = MaterialTheme.typography.titleMedium)
                Switch(checked = AudioEffects.eqOn, onCheckedChange = AudioEffects::updateEqOn)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(eq.numberOfPresets.toInt()) { i ->
                    LumenChip(eq.getPresetName(i.toShort()), false, { AudioEffects.usePreset(i) })
                }
            }
            val range = eq.bandLevelRange
            AudioEffects.levels.forEachIndexed { band, level ->
                val hz = eq.getCenterFreq(band.toShort()) / 1000
                Text("$hz Hz: ${level / 100} dB", style = MaterialTheme.typography.labelMedium)
                LineSlider(
                    value = level.toFloat(),
                    onValueChange = { AudioEffects.updateLevel(band, it.roundToInt()) },
                    valueRange = range[0].toFloat()..range[1].toFloat(),
                    enabled = AudioEffects.eqOn,
                )
            }
        }
        PillAction("Reset", AudioEffects::reset)
    }
}
