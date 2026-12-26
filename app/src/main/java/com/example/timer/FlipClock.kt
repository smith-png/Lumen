package com.example.timer

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import kotlin.math.abs

private val FlipFont = FontFamily(Font(R.font.big_shoulders_extrabold, FontWeight.ExtraBold))

/** A split-flap card. The old top half falls forward, then the new bottom half swings down and settles. */
@Composable
internal fun FlipCard(value: String, width: Dp) {
    val height = width
    var previous by remember { mutableStateOf(value) }
    var current by remember { mutableStateOf(value) }
    val progress = remember { Animatable(2f) } // 0..1 top flap, 1..2 bottom flap

    LaunchedEffect(value) {
        if (value == current) return@LaunchedEffect
        progress.snapTo(0f)
        previous = current
        current = value
        progress.animateTo(1f, tween(280, easing = FastOutLinearInEasing))
        progress.animateTo(2f, spring(dampingRatio = 0.5f, stiffness = 420f))
    }

    Box(Modifier.size(width, height).clearAndSetSemantics { contentDescription = value }) {
        val p = progress.value
        Half(current, width, height, top = true)
        Half(previous, width, height, top = false, shade = { (progress.value.coerceAtMost(1f)) * 0.45f })
        if (p < 1f) {
            Half(previous, width, height, top = true, angle = { -90f * progress.value.coerceIn(0f, 1f) },
                shade = { progress.value.coerceIn(0f, 1f) * 0.55f })
        } else {
            // abs() turns the spring overshoot into a small bounce off the card.
            Half(current, width, height, top = false, angle = { abs(90f * (2f - progress.value)) },
                shade = { (2f - progress.value).coerceIn(0f, 1f) * 0.5f })
        }
    }
}

@Composable
private fun BoxScope.Half(
    text: String,
    width: Dp,
    height: Dp,
    top: Boolean,
    angle: () -> Float = { 0f },
    shade: () -> Float = { 0f },
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val corner = width * 0.1f
    val shape = if (top) RoundedCornerShape(corner, corner, 3.dp, 3.dp) else RoundedCornerShape(3.dp, 3.dp, corner, corner)
    val half = height / 2 - 1.dp // the gap is the hinge line
    Box(
        Modifier
            .align(if (top) Alignment.TopCenter else Alignment.BottomCenter)
            .size(width, half)
            .graphicsLayer {
                rotationX = angle()
                transformOrigin = TransformOrigin(0.5f, if (top) 1f else 0f)
                cameraDistance = 14f * this.density
            }
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    if (top) listOf(colors.surfaceContainerHighest, colors.surfaceContainerHigh)
                    else listOf(colors.surfaceContainer, colors.surfaceContainerHigh),
                ),
            )
            .drawWithContent {
                drawContent()
                drawRect(Color.Black.copy(alpha = shade().coerceIn(0f, 1f)))
            },
    ) {
        Box(
            Modifier
                .wrapContentHeight(Alignment.Top, unbounded = true)
                .size(width, height)
                .offset(y = if (top) 0.dp else -(height - half)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text,
                maxLines = 1,
                softWrap = false,
                color = colors.onSurface,
                style = TextStyle(
                    fontFamily = FlipFont,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = with(density) { (width * 0.78f).toSp() },
                    // The font's own line, so the digits sit on the hinge.
                    lineHeight = with(density) { (width * 0.78f * 1.197f).toSp() },
                    fontFeatureSettings = "tnum",
                ),
            )
        }
    }
}
