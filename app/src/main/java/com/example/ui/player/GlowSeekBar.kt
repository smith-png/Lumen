package com.example.ui.player

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.pow
import kotlin.math.sin

/**
 * A thin seek bar with a flowing, cone-shaped glow behind the playhead, in the accent colour.
 * An invisible Slider on top handles taps, drags and accessibility.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlowSeekBar(
    positionMs: Long,
    durationMs: Long,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val duration = durationMs.coerceAtLeast(1L)
    val position = positionMs.coerceIn(0L, duration)
    val accent = MaterialTheme.colorScheme.primary
    // White-hot head on dark screens; plain accent on light ones, where white would vanish.
    val head = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color.White else accent
    val rail = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)

    var seconds by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        // Stays still when the person has turned animations off.
        while (ValueAnimator.areAnimatorsEnabled()) {
            withFrameMillis { seconds = (it % 1_000_000L) / 1000f }
        }
    }

    Box(modifier = modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val played = size.width * (position.toFloat() / duration.toFloat())
            val middle = size.height / 2f
            val line = 4.dp.toPx()
            val corner = CornerRadius(line / 2f)
            drawRoundRect(rail, Offset(0f, middle - line / 2f), Size(size.width, line), corner)
            if (played <= 0f) return@Canvas

            val length = minOf(played, 150.dp.toPx())
            val start = played - length
            val glow = Brush.horizontalGradient(
                0f to accent.copy(alpha = 0f),
                0.45f to accent,
                1f to head,
                startX = start,
                endX = played,
            )
            // Two rippling layers, each drawn three times at growing widths for a soft edge.
            for ((phase, speed, strength) in listOf(Triple(0f, 3f, 0.75f), Triple(2.4f, 2.1f, 0.55f))) {
                for ((width, fade) in listOf(1.25f to 0.2f, 1f to 0.35f, 0.7f to 0.55f)) {
                    fun edge(step: Int, side: Float): Float {
                        val t = step / 50f
                        val spread = 1f - t
                        val wave = sin(t * 150f / 22f + seconds * speed + phase + side) * 3.5f * spread
                        return middle + (side * (0.5f + 16f * spread.pow(1.25f)) * width + wave).dp.toPx()
                    }
                    val path = Path()
                    path.moveTo(start, edge(0, -1f))
                    for (i in 1..50) path.lineTo(start + length * i / 50f, edge(i, -1f))
                    for (i in 50 downTo 0) path.lineTo(start + length * i / 50f, edge(i, 1f))
                    path.close()
                    drawPath(path, glow, alpha = 0.9f * strength * fade)
                }
            }

            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(accent, head), startX = 0f, endX = played),
                topLeft = Offset(0f, middle - line / 2f),
                size = Size(played, line),
                cornerRadius = corner,
            )
        }
        Slider(
            value = position.toFloat(),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = 0f..duration.toFloat(),
            thumb = { Spacer(Modifier.size(width = 2.dp, height = 44.dp)) },
            track = { Spacer(Modifier.fillMaxWidth().height(4.dp)) },
            modifier = Modifier.fillMaxWidth().testTag("player_seek_slider"),
        )
    }
}
