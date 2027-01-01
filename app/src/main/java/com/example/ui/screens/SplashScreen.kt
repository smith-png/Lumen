package com.example.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AccentStore
import com.example.ui.theme.LumenCream
import com.example.ui.theme.DmSansFontFamily
import kotlin.math.floor
import kotlinx.coroutines.delay

private const val TURNS = 1
private const val APPEAR_MS = 600
private const val TURN_MS = 900
private const val SPIN_END_MS = APPEAR_MS + TURNS * TURN_MS
private const val WORD_START_MS = SPIN_END_MS + 250
private const val WORD_MS = 700
private const val END_MS = WORD_START_MS + WORD_MS + 1100

private val InOut = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)

/** One 3D pane at each depth, back to front: scaleX, scaleY, x, y, light (384px icon space). */
private val PaneFrames = arrayOf(
    floatArrayOf(0.69f, 0.446f, -70f, 126f, 0.45f),
    floatArrayOf(0.823f, 0.587f, 5f, 94.4f, 0.573f),
    floatArrayOf(0.985f, 0.773f, 88.3f, 51.5f, 0.811f),
    floatArrayOf(1f, 1f, 204f, 0f, 1f),
    floatArrayOf(1.29f, 1.29f, 354f, -66f, 1f),
)

@Composable
internal fun LumenSplashOverlay(animationsEnabled: Boolean, onPlayed: () -> Unit) {
    val clock = remember { Animatable(if (animationsEnabled) 0f else END_MS.toFloat()) }
    LaunchedEffect(Unit) {
        if (animationsEnabled) {
            clock.animateTo(END_MS.toFloat(), tween(END_MS, easing = LinearEasing))
        } else {
            delay(200L)
        }
        onPlayed()
    }

    val pane = ImageBitmap.imageResource(AccentStore.current.pane)
    val measurer = rememberTextMeasurer()
    val backdrop = MaterialTheme.colorScheme.background
    val ink = MaterialTheme.colorScheme.onBackground
    val description = stringResource(R.string.cd_lumen_logo)

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .background(backdrop)
            // Swallow touches so nothing underneath reacts while the splash is up.
            .pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } }
            }
            .semantics { contentDescription = description }
            .testTag("lumen_splash_screen"),
    ) {
        val t = clock.value
        val appear = LinearOutSlowInEasing.transform((t / APPEAR_MS).coerceIn(0f, 1f))
        val turn = InOut.transform(((t - APPEAR_MS) / (TURNS * TURN_MS)).coerceIn(0f, 1f)) * TURNS
        val word = InOut.transform(((t - WORD_START_MS) / WORD_MS).coerceIn(0f, 1f))

        val text = measurer.measure(
            text = "lumen",
            style = TextStyle(
                color = ink,
                fontFamily = DmSansFontFamily,
                fontWeight = FontWeight.Medium,
                // From dp, so the system font scale can't break the lockup.
                fontSize = 34.dp.toSp(),
                letterSpacing = 2.dp.toSp(),
            ),
            softWrap = false,
            maxLines = 1,
        )
        val textWidth = text.size.width.toFloat()
        val gap = 14.dp.toPx()
        val restSize = 76.dp.toPx()
        val heroSize = 120.dp.toPx() * (0.7f + 0.3f * appear)
        val iconSize = heroSize + (restSize - heroSize) * word
        val lockupCentre = (size.width - restSize - gap - textWidth) / 2f + restSize / 2f
        val iconX = center.x + (lockupCentre - center.x) * word

        if (word > 0f) {
            val edge = iconX + iconSize / 2f
            clipRect(left = edge) {
                drawText(
                    textLayoutResult = text,
                    alpha = word,
                    topLeft = Offset(edge + gap - (1f - word) * textWidth, center.y - text.size.height / 2f),
                )
            }
        }
        drawPanes(pane, Offset(iconX, center.y), iconSize, turn, appear)
    }
}

private fun DrawScope.drawPanes(pane: ImageBitmap, centre: Offset, iconSize: Float, turn: Float, alpha: Float) {
    val k = iconSize / 384f
    val phase = turn - floor(turn)
    // Depth -1 is arriving at the back; depth 2 is leaving at the front.
    for (depth in -1..2) {
        val at = depth + phase
        val paneAlpha = when {
            at < 0f -> 1f + at
            at > 2f -> 1f - (at - 2f) * 1.15f
            else -> 1f
        }.coerceIn(0f, 1f)
        if (paneAlpha <= 0f) continue
        val i = (floor(at).toInt() + 1).coerceIn(0, PaneFrames.size - 2)
        val f = at + 1 - i
        fun value(n: Int) = PaneFrames[i][n] + (PaneFrames[i + 1][n] - PaneFrames[i][n]) * f
        val light = value(4)
        withTransform({
            translate(centre.x - 192f * k, centre.y - 192f * k)
            scale(k, k, Offset.Zero)
            translate(value(2), value(3))
            scale(value(0), value(1), Offset.Zero)
        }) {
            drawImage(
                image = pane,
                alpha = paneAlpha * alpha,
                colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(light, light, light, 1f) }),
            )
        }
    }
}
