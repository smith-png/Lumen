package com.example.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import com.example.playback.AudioEffects
import com.example.ui.components.LineSlider
import com.example.ui.components.LumenChip
import com.example.ui.components.PillAction
import kotlin.math.roundToInt

@Composable
fun AudioEffectsControls(modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    LaunchedEffect(Unit) { AudioEffects.load(context) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (AudioEffects.booster != null) {
            Text("Volume boost: ${100 + AudioEffects.boost / 6}%", style = MaterialTheme.typography.titleMedium)
            LineSlider(
                value = AudioEffects.boost.toFloat(),
                onValueChange = { AudioEffects.updateBoost(it.roundToInt()) },
                valueRange = 0f..600f,
            )
        } else {
            Text("Play something to set volume boost.", style = MaterialTheme.typography.labelMedium)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Equaliser", style = MaterialTheme.typography.titleMedium)
            Switch(checked = AudioEffects.eqOn, onCheckedChange = AudioEffects::updateEqOn)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AudioEffects.presets.forEach { (name, values) ->
                LumenChip(name, AudioEffects.eqOn && AudioEffects.levels == values, { AudioEffects.usePreset(values) })
            }
        }
        Row(Modifier.fillMaxWidth()) {
            AudioEffects.bandHz.forEachIndexed { band, hz ->
                val level = AudioEffects.levels[band]
                val name = if (hz < 1000) "$hz" else "${(hz / 1000f).toString().removeSuffix(".0")}k"
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val db = (level / 100f).roundToInt()
                    Text(if (db > 0) "+$db" else "$db", style = MaterialTheme.typography.labelMedium)
                    BandSlider(level, "$name hertz", AudioEffects.eqOn) { AudioEffects.updateLevel(band, it) }
                    Text(name, style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        PillAction("Reset", AudioEffects::reset)
    }
}

/** An upright slider, filled from the 0 dB middle. */
@Composable
private fun BandSlider(level: Int, label: String, enabled: Boolean, onChange: (Int) -> Unit) {
    val max = AudioEffects.MAX_LEVEL
    val change by rememberUpdatedState(onChange)
    val accent = MaterialTheme.colorScheme.primary
    val rail = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    val input = if (enabled) {
        Modifier
            .pointerInput(Unit) {
                detectTapGestures { change(levelAt(it.y, size.height, 10.dp.toPx())) }
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures { pointer, _ ->
                    pointer.consume()
                    change(levelAt(pointer.position.y, size.height, 10.dp.toPx()))
                }
            }
    } else {
        Modifier
    }
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(180.dp)
            .then(input)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(level / 100f, -max / 100f..max / 100f)
                if (enabled) setProgress { change((it * 100).roundToInt()); true }
            },
    ) {
        val pad = 10.dp.toPx()
        val x = size.width / 2
        val y = pad + (size.height - 2 * pad) * (1f - (level + max) / (2f * max))
        val alpha = if (enabled) 1f else 0.4f
        drawLine(rail, Offset(x, pad), Offset(x, size.height - pad), 4.dp.toPx(), StrokeCap.Round)
        drawLine(accent, Offset(x, size.height / 2), Offset(x, y), 4.dp.toPx(), StrokeCap.Round, alpha = alpha)
        drawCircle(accent, 8.dp.toPx(), Offset(x, y), alpha = alpha)
    }
}

private fun levelAt(y: Float, height: Int, pad: Float): Int {
    val fraction = 1f - ((y - pad) / (height - 2 * pad)).coerceIn(0f, 1f)
    return ((fraction * 2 - 1) * AudioEffects.MAX_LEVEL / 100).roundToInt() * 100
}
