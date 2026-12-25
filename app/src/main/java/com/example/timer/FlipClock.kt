package com.example.timer

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DmSansFontFamily
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// A flip clock is a physical object, so its colours stay the same in light and dark themes.
private val Paint = Color(0xFFEDE8DC)
private val TopFlap = listOf(Color(0xFF343338), Color(0xFF242327))
private val BottomFlap = listOf(Color(0xFF2B2A2F), Color(0xFF1E1D21))

/**
 * A split-flap card. Tap it to flip it again, or pull it down to peek at the next number.
 * [range] is the set of numbers this card carries.
 */
@Composable
internal fun FlipCard(value: String, range: IntRange, width: Dp) {
    val height = width * 1.32f
    var previous by remember { mutableStateOf(value) }
    var current by remember { mutableStateOf(value) }
    var held by remember { mutableStateOf(false) } // the finger owns the card
    var job by remember { mutableStateOf<Job?>(null) }
    val progress = remember { Animatable(2f) } // 0..1 top flap, 1..2 bottom flap
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    suspend fun start(next: String) {
        progress.snapTo(0f)
        previous = current
        current = next
    }
    suspend fun fall() {
        if (progress.value < 1f) progress.animateTo(1f, tween(260, easing = FastOutLinearInEasing))
        progress.animateTo(2f, spring(dampingRatio = 0.45f, stiffness = 460f))
    }

    LaunchedEffect(value, held) {
        if (!held && value != current) {
            start(value)
            fall()
        }
    }

    fun replay() {
        job?.cancel()
        held = true
        job = scope.launch {
            start(current)
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            fall()
            held = false
        }
    }

    fun grab() {
        job?.cancel()
        held = true
        val number = current.toIntOrNull() ?: range.first
        val next = if (number >= range.last) range.first else number + 1
        job = scope.launch { start("%02d".format(next)) }
    }

    fun release() {
        job = scope.launch {
            if (progress.value > 0.6f) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                fall()
                delay(900L) // long enough to read, then back to the real time
            } else {
                progress.animateTo(0f, spring(stiffness = 600f))
                current = previous
                progress.snapTo(2f)
            }
            held = false
        }
    }

    Box(
        Modifier
            .size(width, height)
            .pointerInput(range) { detectTapGestures { replay() } }
            .pointerInput(range) {
                var pulled = 0f
                detectVerticalDragGestures(
                    onDragStart = { pulled = 0f; grab() },
                    onDragEnd = { release() },
                    onDragCancel = { release() },
                ) { change, amount ->
                    change.consume()
                    pulled += amount
                    val target = (pulled / (size.height * 0.4f)).coerceIn(0f, 2f)
                    scope.launch { progress.snapTo(target) }
                }
            }
            .clearAndSetSemantics { contentDescription = value },
    ) {
        val falling = progress.value < 1f

        // Edges of the flaps stacked behind, above and below.
        for (layer in 3 downTo 1) {
            val inset = 2.dp * layer
            Box(
                Modifier.align(Alignment.BottomCenter).offset(y = 3.dp * layer)
                    .size(width - inset * 2, 16.dp)
                    .clip(RoundedCornerShape(bottomStart = width * 0.09f, bottomEnd = width * 0.09f))
                    .background(if (layer % 2 == 0) Color(0xFF121215) else Color(0xFF2A292E)),
            )
        }

        Half(current, width, height, top = true, shade = { (1f - progress.value).coerceIn(0f, 1f) * 0.35f })
        Half(previous, width, height, top = false, shade = { progress.value.coerceIn(0f, 1f) * 0.6f })
        if (falling) {
            Half(previous, width, height, top = true, angle = { -90f * progress.value.coerceIn(0f, 1f) },
                shade = { progress.value.coerceIn(0f, 1f) * 0.6f })
        } else {
            // abs() turns the spring overshoot into a small bounce off the stack.
            Half(current, width, height, top = false, angle = { abs(90f * (2f - progress.value)) },
                shade = { (2f - progress.value).coerceIn(0f, 1f) * 0.55f })
        }

        // Hinge slot and the two axle pins.
        Box(Modifier.align(Alignment.Center).size(width, 3.dp).background(Color(0xFF050506)))
        listOf(Alignment.CenterStart, Alignment.CenterEnd).forEach { side ->
            Box(
                Modifier.align(side).size(width * 0.045f, width * 0.16f)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(Color(0xFF4A494F), Color(0xFF9A98A0), Color(0xFF3A393F)))),
            )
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
    val density = LocalDensity.current
    val corner = width * 0.09f
    val shape = if (top) RoundedCornerShape(corner, corner, 2.dp, 2.dp) else RoundedCornerShape(2.dp, 2.dp, corner, corner)
    val half = height / 2
    Box(
        Modifier
            .align(if (top) Alignment.TopCenter else Alignment.BottomCenter)
            .size(width, half)
            .graphicsLayer {
                rotationX = angle()
                transformOrigin = TransformOrigin(0.5f, if (top) 1f else 0f)
                cameraDistance = 11f * this.density
            }
            .clip(shape)
            .background(Brush.verticalGradient(if (top) TopFlap else BottomFlap))
            // Drawn over the number too, so paint and flap are lit as one surface.
            .drawWithContent {
                drawContent()
                drawRect(Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.06f), Color.Transparent, Color.Black.copy(alpha = 0.14f)),
                    end = Offset(size.width, size.height),
                ))
                drawLine(Color.White.copy(alpha = 0.16f), Offset(0f, 1f), Offset(size.width, 1f), 2f)
                drawRect(Color.Black.copy(alpha = shade().coerceIn(0f, 1f)))
            },
    ) {
        Box(
            Modifier
                .wrapContentHeight(Alignment.Top, unbounded = true)
                .size(width, height)
                .offset(y = if (top) 0.dp else -half),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text,
                maxLines = 1,
                softWrap = false,
                color = Paint,
                style = TextStyle(
                    fontFamily = DmSansFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = with(density) { (width * 0.64f).toSp() },
                    fontFeatureSettings = "tnum",
                ),
            )
        }
    }
}
