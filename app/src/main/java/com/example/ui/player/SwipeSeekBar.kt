package com.example.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import com.example.data.MediaStoreScanner
import kotlin.math.abs
import kotlin.math.roundToInt

/** The "+10" pill that rides the seek bar's playhead during a swipe or double tap. */
@Composable
fun SeekPill(fraction: Float, changeMs: Long) {
    val scheme = MaterialTheme.colorScheme
    val seconds = abs(changeMs) / 1000
    val amount = if (seconds < 60) "$seconds" else MediaStoreScanner.formatDuration(abs(changeMs))
    MorphText(
        text = (if (changeMs < 0) "−" else "+") + amount,
        style = MaterialTheme.typography.labelLarge,
        color = scheme.onPrimary,
        modifier = Modifier
            .layout { measurable, constraints ->
                val pill = measurable.measure(constraints.copy(minWidth = 0))
                val x = (constraints.maxWidth * fraction.coerceIn(0f, 1f) - pill.width / 2f).roundToInt()
                    .coerceIn(0, (constraints.maxWidth - pill.width).coerceAtLeast(0))
                layout(constraints.maxWidth, pill.height) { pill.place(x, 0) }
            }
            .background(scheme.primary, CircleShape)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}
