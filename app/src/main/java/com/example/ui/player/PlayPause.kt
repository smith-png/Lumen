package com.example.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

// Each half of the play triangle turns into one pause bar. Points are fractions of the icon.
private val playHalves = listOf(
    listOf(Offset(0.28f, 0.18f), Offset(0.55f, 0.34f), Offset(0.55f, 0.66f), Offset(0.28f, 0.82f)),
    listOf(Offset(0.55f, 0.34f), Offset(0.82f, 0.50f), Offset(0.82f, 0.50f), Offset(0.55f, 0.66f)),
)
private val pauseBars = listOf(
    listOf(Offset(0.24f, 0.19f), Offset(0.40f, 0.19f), Offset(0.40f, 0.81f), Offset(0.24f, 0.81f)),
    listOf(Offset(0.60f, 0.19f), Offset(0.76f, 0.19f), Offset(0.76f, 0.81f), Offset(0.60f, 0.81f)),
)

/** A play triangle that morphs into pause bars and back. */
@Composable
fun PlayPauseMorph(
    showPause: Boolean,
    description: String?,
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
) {
    val t by animateFloatAsState(
        if (showPause) 1f else 0f, spring(0.8f, Spring.StiffnessMediumLow), label = "play_pause",
    )
    Canvas(modifier.semantics { if (description != null) contentDescription = description }) {
        playHalves.zip(pauseBars).forEach { (play, pause) ->
            val path = Path()
            play.zip(pause).forEachIndexed { i, (from, to) ->
                val x = (from.x + (to.x - from.x) * t) * size.width
                val y = (from.y + (to.y - from.y) * t) * size.height
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, color)
            drawPath(path, color, style = Stroke(size.width * 0.07f, join = StrokeJoin.Round))
        }
    }
}

/** Pops in the middle of the video after a double tap, then fades. */
@Composable
fun PlayPauseBadge(nonce: Int, paused: Boolean, modifier: Modifier = Modifier) {
    val progress = remember { Animatable(1f) }
    // Only a new tap plays it, not the layout being rebuilt.
    val initial = remember { nonce }
    LaunchedEffect(nonce) {
        if (nonce != initial) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(550))
        }
    }
    if (progress.value >= 1f) return
    Box(
        modifier
            .graphicsLayer {
                val p = progress.value
                val scale = 0.7f + 0.3f * (p * 3f).coerceAtMost(1f)
                scaleX = scale
                scaleY = scale
                alpha = ((1f - p) * 2f).coerceAtMost(1f)
            }
            .size(84.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        PlayPauseMorph(paused, null, Modifier.size(40.dp), MaterialTheme.colorScheme.onPrimary)
    }
}
