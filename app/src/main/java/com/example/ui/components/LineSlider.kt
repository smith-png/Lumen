package com.example.ui.components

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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/** Colours of the thin bar: rail, then the accent fading to the head colour. */
@Composable
fun lineBarColors(): Triple<Color, Color, Color> {
    val accent = MaterialTheme.colorScheme.primary
    val head = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color.White else accent
    return Triple(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f), accent, head)
}

fun DrawScope.drawLineBar(fraction: Float, colors: Triple<Color, Color, Color>, alpha: Float = 1f) {
    val (rail, accent, head) = colors
    val line = 4.dp.toPx()
    val top = (size.height - line) / 2f
    val corner = CornerRadius(line / 2f)
    drawRoundRect(rail, Offset(0f, top), Size(size.width, line), corner, alpha = alpha)
    val filled = size.width * fraction.coerceIn(0f, 1f)
    if (filled > 0f) {
        drawRoundRect(
            brush = Brush.horizontalGradient(listOf(accent, head), startX = 0f, endX = filled),
            topLeft = Offset(0f, top),
            size = Size(filled, line),
            cornerRadius = corner,
            alpha = alpha,
        )
    }
}

/** The seek bar's thin gradient line, without the glow, for every other slider. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LineSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    enabled: Boolean = true,
) {
    val colors = lineBarColors()
    val fraction = (value - valueRange.start) / (valueRange.endInclusive - valueRange.start)
    Box(modifier = modifier.fillMaxWidth().height(44.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) { drawLineBar(fraction, colors, if (enabled) 1f else 0.4f) }
        // Invisible, but handles taps, drags and accessibility.
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            thumb = { Spacer(Modifier.size(width = 2.dp, height = 44.dp)) },
            track = { Spacer(Modifier.fillMaxWidth().height(4.dp)) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
