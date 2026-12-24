package com.example.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource

val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/** Height covered by the floating bottom bar, so lists can scroll behind it. */
val LocalBottomBarInset = compositionLocalOf<Dp> { 0.dp }

/** Marks content that floating surfaces blur. */
@Composable
fun Modifier.lumenHazeSource(): Modifier {
    val state = LocalHazeState.current ?: return this
    return hazeSource(state)
}

/** Gaussian blur behind a floating surface; a solid-ish tint where blur is unsupported. */
@Composable
fun Modifier.lumenGlass(): Modifier {
    val base = MaterialTheme.colorScheme.surfaceContainerLow
    return hazeEffect(
        state = LocalHazeState.current,
        style = HazeStyle(
            backgroundColor = MaterialTheme.colorScheme.background,
            tint = HazeTint(base.copy(alpha = 0.6f)),
            blurRadius = 24.dp,
            noiseFactor = 0f,
            fallbackTint = HazeTint(base.copy(alpha = 0.95f)),
        ),
    )
}
