package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch

/** Dialogs fade and settle in, and fade out before they close. */
@Composable
fun rememberDialogMotion(): Pair<Modifier, (() -> Unit) -> Unit> {
    val shown = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(200)) }
    val modifier = Modifier.graphicsLayer {
        alpha = shown.value
        scaleX = 0.94f + 0.06f * shown.value
        scaleY = scaleX
    }
    val close: (() -> Unit) -> Unit = { then ->
        if (!closing) scope.launch {
            closing = true
            shown.animateTo(0f, tween(130))
            then()
            // Still here, e.g. the input was refused: come back.
            closing = false
            shown.animateTo(1f, tween(200))
        }
    }
    return modifier to close
}
