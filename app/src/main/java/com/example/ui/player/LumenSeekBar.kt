package com.example.ui.player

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * A thin flat seek bar in the accent colour, fading to white at the playhead.
 * An invisible Slider on top handles taps, drags and accessibility.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LumenSeekBar(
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

    Box(modifier = modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val played = size.width * (position.toFloat() / duration.toFloat())
            val middle = size.height / 2f
            val line = 4.dp.toPx()
            val corner = CornerRadius(line / 2f)
            drawRoundRect(rail, Offset(0f, middle - line / 2f), Size(size.width, line), corner)
            if (played <= 0f) return@Canvas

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
