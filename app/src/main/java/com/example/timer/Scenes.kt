package com.example.timer

import androidx.compose.foundation.Canvas
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import kotlin.math.*

internal enum class Scene(
    val label: String, val top: Color, val low: Color, val orb: Color, val near: Color, val far: Color,
) {
    OFF("Off", Color.Black, Color.Black, Color.Black, Color.Black, Color.Black),
    DAWN("Dawn hills", Color(0xFF7FA3A8), Color(0xFFEFE3C4), Color(0xFFFFF0D0), Color(0xFF3C5A50), Color(0xFF9DB6B4)),
    DUSK("Desert dusk", Color(0xFF3A2352), Color(0xFFF08A5D), Color(0xFFFFD27A), Color(0xFF431D36), Color(0xFFB5607A)),
}

/** Colours that stay readable over a scene. Layouts are untouched. */
@Composable
internal fun SceneTheme(scene: Scene, content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val colors = when (scene) {
        Scene.OFF -> base
        Scene.DAWN -> lightColorScheme(
            primary = Color(0xFF2F5247), tertiary = Color(0xFF7A5230), onSurface = Color(0xFF17231F),
            onSurfaceVariant = Color(0xFF34463F), surfaceContainerLow = Color(0x99FFFFFF),
            outlineVariant = Color(0x5517231F),
        )
        Scene.DUSK -> darkColorScheme(
            primary = Color(0xFFFFD27A), surfaceContainerLow = Color(0x80200F2A),
            onSurface = Color.White, outlineVariant = Color(0x55FFFFFF),
        )
    }
    MaterialTheme(colorScheme = colors, typography = MaterialTheme.typography) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurface, content = content)
    }
}

private fun noise(a: Int, b: Int): Float {
    val v = sin(a * 127.1 + b * 311.7) * 43758.5453
    return (v - floor(v)).toFloat()
}

/** Ridges glide towards the viewer; the sun crosses the sky as [progress] goes from 0 to 1. */
@Composable
internal fun SceneBackground(scene: Scene, progress: Float, modifier: Modifier = Modifier) {
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time = (it - start) / 1e9f }
    }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val horizon = h * 0.5f
        drawRect(Brush.verticalGradient(listOf(scene.top, scene.low), endY = horizon))
        drawRect(lerp(scene.far, scene.low, 0.7f), Offset(0f, horizon))
        if (scene == Scene.DUSK) repeat(70) { i ->
            val a = 0.3f + 0.4f * abs(sin(time * 0.6f + i))
            drawCircle(Color.White.copy(alpha = a), 1.5f, Offset(noise(i, 1) * w, noise(i, 2) * horizon * 0.8f))
        }
        val p = progress.coerceIn(0f, 1f)
        val sun = Offset(w * (0.1f + 0.8f * p), horizon * (1f - 0.72f * sin(PI.toFloat() * (0.08f + 0.84f * p))))
        val r = minOf(w, h) * 0.055f
        drawCircle(Brush.radialGradient(listOf(scene.orb.copy(alpha = 0.6f), Color.Transparent), sun, r * 3f), r * 3f, sun)
        drawCircle(scene.orb, r, sun)

        // Still mountains far away, with rounded peaks.
        val mountains = Path().apply {
            moveTo(0f, horizon + 2f)
            for (s in 0..120) {
                val u = s / 120f * 8f
                val i = u.toInt()
                val q = 0.5f - 0.5f * cos(PI.toFloat() * (u - i))
                val y = noise(i, 0) + (noise(i + 1, 0) - noise(i, 0)) * q
                lineTo(w * s / 120f, horizon - h * (0.03f + y * 0.11f))
            }
            lineTo(w, horizon + 2f)
            close()
        }
        drawPath(mountains, lerp(scene.far, scene.low, 0.45f))

        val cam = time * 0.9f
        val f = maxOf(w, h) * 0.55f
        val spacing = 14 // larger means fewer hills
        var n = ((cam.toInt() / spacing) + 3) * spacing
        while (n > cam) {
            val z = n - cam
            val k = f / z
            val fog = (z / 42f).coerceIn(0f, 1f).pow(0.8f)
            val colour = lerp(lerp(scene.near, scene.far, fog), scene.low, fog * 0.75f)
            val ridge = Path().apply {
                moveTo(0f, h)
                for (s in 0..90) {
                    val sx = w * s / 90f
                    val x = (sx - w / 2) / k
                    var side = ((abs(x) - 0.6f) / 8f).coerceIn(0f, 1f)
                    side = side * side * (3 - 2 * side)
                    val height = side * (1.3f + sin(x * 0.35f + n * 0.19f) * 0.9f + sin(x * 0.6f - n * 0.31f) * 0.2f) +
                        sin(x * 0.5f + n * 0.45f) * 0.06f
                    lineTo(sx, horizon + (3f - height) * k)
                }
                lineTo(w, h)
                close()
            }
            drawPath(
                ridge,
                Brush.verticalGradient(
                    listOf(colour, lerp(colour, scene.low, 0.5f)),
                    startY = horizon + 0.8f * k, endY = horizon + 2.8f * k,
                ),
            )
            n -= spacing
        }
    }
}
