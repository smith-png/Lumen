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

/** The only thing on screen while swiping: a thin bar with the change riding the playhead. */
@Composable
fun SwipeSeekBar(targetMs: Long?, startMs: Long, durationMs: Long, modifier: Modifier = Modifier) {
    // Keeps the last target so the bar can fade out in place.
    var last by remember { mutableLongStateOf(0L) }
    if (targetMs != null) last = targetMs
    AnimatedVisibility(targetMs != null, modifier, enter = fadeIn(tween(150)), exit = fadeOut(tween(300))) {
        val fraction = (last.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
        val change = last - startMs
        val scheme = MaterialTheme.colorScheme
        val seconds = abs(change) / 1000
        val amount = if (seconds < 60) "$seconds" else MediaStoreScanner.formatDuration(abs(change))
        Box(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 24.dp).height(28.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.3f), CircleShape))
            Box(Modifier.fillMaxWidth(fraction).height(4.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
            MorphText(
                text = (if (change < 0) "−" else "+") + amount,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val pill = measurable.measure(constraints.copy(minWidth = 0))
                        val x = (constraints.maxWidth * fraction - pill.width / 2f).roundToInt()
                            .coerceIn(0, (constraints.maxWidth - pill.width).coerceAtLeast(0))
                        layout(constraints.maxWidth, pill.height) { pill.place(x, 0) }
                    }
                    .background(scheme.primary, CircleShape)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
    }
}
