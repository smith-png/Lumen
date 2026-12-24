package com.example.ui.player

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.composed
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import com.example.ui.components.lumenPressScale

/** Lays out related player controls. Each button draws its own raised face. */
@Composable
fun PillGroup(
    modifier: Modifier = Modifier,
    arrangement: Arrangement.Horizontal = Arrangement.spacedBy(8.dp),
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier.padding(vertical = 4.dp),
        horizontalArrangement = arrangement,
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** A solid face on a dark edge; it sinks into the edge while pressed. */
fun Modifier.raised(source: InteractionSource, face: Color, shape: Shape): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val drop by animateDpAsState(if (pressed) 3.dp else 0.dp, label = "raised_drop")
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, label = "raised_scale")
    this
        .graphicsLayer {
            translationY = drop.toPx()
            scaleX = scale
            scaleY = scale
        }
        .drawBehind {
            val outline = shape.createOutline(size, layoutDirection, this)
            translate(top = (3.dp - drop).toPx()) {
                drawOutline(outline, Color.Black.copy(alpha = 0.65f))
            }
            drawOutline(outline, face)
            drawOutline(
                outline,
                Brush.verticalGradient(0f to Color.White.copy(alpha = 0.16f), 0.4f to Color.Transparent),
                style = Stroke(1.dp.toPx()),
            )
        }
        .clip(shape)
}

/** A raised round button, filled with the accent colour while its feature is on. */
@Composable
fun PillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    size: Dp = 44.dp,
    shape: Shape = CircleShape,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.6f)
            .raised(source, if (active) colors.primary else colors.surfaceContainerHigh, shape)
            .clickable(source, LocalIndication.current, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides if (active) colors.onPrimary else colors.onSurface,
            content = content,
        )
    }
}
