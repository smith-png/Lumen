package com.example.timer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlin.math.*

internal enum class Scene(
    val label: String, val top: Color, val low: Color, val orb: Color, val near: Color, val far: Color,
) {
    OFF("None", Color.Black, Color.Black, Color.Black, Color.Black, Color.Black),
    DAWN("Dawn hills", Color(0xFF4F8FA8), Color(0xFFF6DFA6), Color(0xFFFFF3C4), Color(0xFF1F4A38), Color(0xFF4F8A84)),
    DUSK("Desert dusk", Color(0xFF241C62), Color(0xFFF59A66), Color(0xFFFFD27A), Color(0xFF26165A), Color(0xFF9A5C9E)),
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
            primary = Color(0xFFFFD27A), onPrimary = Color(0xFF381E72),
            surfaceContainerLow = Color(0x8A1E1650), surfaceContainer = Color(0xFF261D5C),
            surfaceContainerHigh = Color(0xFF2E2468), secondaryContainer = Color(0xFF3B2E80),
            onSurface = Color.White, outlineVariant = Color(0x55FFFFFF),
        )
    }
    // Colours glide when the scene or theme changes.
    @Composable
    fun ease(target: Color) = animateColorAsState(target, tween(500), label = "color").value
    val eased = colors.copy(
        background = ease(colors.background), primary = ease(colors.primary), onPrimary = ease(colors.onPrimary),
        tertiary = ease(colors.tertiary), onSurface = ease(colors.onSurface),
        onSurfaceVariant = ease(colors.onSurfaceVariant), outlineVariant = ease(colors.outlineVariant),
        surfaceContainerLow = ease(colors.surfaceContainerLow), surfaceContainer = ease(colors.surfaceContainer),
        surfaceContainerHigh = ease(colors.surfaceContainerHigh),
        surfaceContainerHighest = ease(colors.surfaceContainerHighest),
        secondaryContainer = ease(colors.secondaryContainer),
    )
    MaterialTheme(colorScheme = eased, typography = MaterialTheme.typography) {
        CompositionLocalProvider(LocalContentColor provides eased.onSurface, content = content)
    }
}

private fun noise(a: Int, b: Int): Float {
    val v = sin(a * 127.1 + b * 311.7) * 43758.5453
    return (v - floor(v)).toFloat()
}

/**
 * Ridges glide towards the viewer; the sun crosses the sky as [progress] goes from 0 to 1.
 * With [still] nothing moves and the sun sits exactly at [progress].
 */
@Composable
internal fun SceneBackground(scene: Scene, progress: () -> Float, modifier: Modifier = Modifier,
    still: Boolean = false,
    lift: () -> Float = { 0f }, // 1 keeps the sun above the immersive digits
) {
    var time by remember { mutableFloatStateOf(0f) }
    // The sun is read every frame, so it moves evenly. After a reset it sets, then rises from the start.
    val target by rememberUpdatedState(progress)
    var shown by remember { mutableFloatStateOf(progress()) }
    var dip by remember { mutableFloatStateOf(0f) } // 0 is in the sky, 1 is below the hills
    LaunchedEffect(still) {
        if (still) return@LaunchedEffect
        var setting = false
        var jumping = false // gliding to a new place, e.g. after a preset change
        var previous = target().coerceIn(0f, 1f)
        val start = withFrameNanos { it }
        var last = start
        while (true) withFrameNanos { frame ->
            time = (frame - start) / 1e9f
            val step = ((frame - last) / 1e9f).coerceIn(0f, 0.05f)
            last = frame
            val goal = target().coerceIn(0f, 1f)
            val gap = goal - shown
            if (abs(goal - previous) > 0.01f) jumping = true
            previous = goal
            if (gap < -0.02f) setting = true
            if (setting) {
                dip = (dip + step / 0.8f).coerceAtMost(1f)
                if (dip == 1f) {
                    shown = goal // moved while out of sight
                    setting = false
                }
            } else {
                dip = (dip - step / 1.1f).coerceAtLeast(0f)
                // Normal running follows the timer exactly; only jumps are smoothed.
                if (abs(gap) < 0.003f) jumping = false
                shown = if (jumping) shown + gap * (1f - exp(-4f * step)) else goal
            }
        }
    }
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val horizon = h * 0.5f
        val sky = if (scene == Scene.DUSK) {
            Brush.verticalGradient(
                0f to scene.top, 0.3f to Color(0xFF6C478F), 0.62f to Color(0xFFD5718A), 1f to scene.low,
                endY = horizon,
            )
        } else {
            Brush.verticalGradient(listOf(scene.top, scene.low), endY = horizon)
        }
        drawRect(sky)
        // Dawn keeps less haze, so its hill layers stay distinct.
        val haze = if (scene == Scene.DAWN) 0.5f else 0.75f
        val ground = lerp(scene.far, scene.low, 0.7f)
        drawRect(ground, Offset(0f, horizon))
        if (scene == Scene.DUSK) repeat(70) { i ->
            val a = 0.3f + 0.4f * abs(sin(time * 0.6f + i))
            drawCircle(Color.White.copy(alpha = a), 1.5f, Offset(noise(i, 1) * w, noise(i, 2) * horizon * 0.8f))
        }
        val p = if (still) target().coerceIn(0f, 1f) else shown
        val r = minOf(w, h) * 0.055f
        val rise = sin(PI.toFloat() * (0.08f + 0.84f * p))
        val low = horizon * (1f - 0.72f * rise)
        val arc = low + (h * (0.17f - 0.09f * rise) - low) * lift()
        val eased = dip * dip * (3f - 2f * dip)
        val sun = Offset(w * (0.1f + 0.8f * p), arc + (horizon + r * 3.2f - arc) * eased)
        // Clipped at the horizon, so it disappears behind the land.
        clipRect(bottom = horizon) {
            // A wide, faint light that fades into the sky.
            val reach = r * 9f
            drawCircle(
                Brush.radialGradient(
                    0f to scene.orb.copy(alpha = 0.28f),
                    0.2f to scene.orb.copy(alpha = 0.15f),
                    0.5f to scene.orb.copy(alpha = 0.05f),
                    1f to scene.orb.copy(alpha = 0f),
                    center = sun, radius = reach,
                ),
                reach, sun,
            )
            drawCircle(
                Brush.verticalGradient(
                    listOf(lerp(scene.orb, Color.White, 0.5f), scene.orb, lerp(scene.orb, Color(0xFFFF9A56), 0.45f)),
                    startY = sun.y - r, endY = sun.y + r,
                ),
                r, sun,
            )
        }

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
        // The mountains melt into the ground colour at the horizon, leaving no seam.
        val peak = lerp(scene.far, scene.low, if (scene == Scene.DAWN) 0.25f else 0.45f)
        drawPath(
            mountains,
            Brush.verticalGradient(
                0f to peak, 0.3f to peak, 1f to ground,
                startY = horizon - h * 0.14f, endY = horizon,
            ),
        )

        val cam = time * 0.9f
        val f = maxOf(w, h) * 0.55f
        val spacing = 14 // larger means fewer hills
        var n = ((cam.toInt() / spacing) + 3) * spacing
        while (n > cam) {
            val z = n - cam
            val k = f / z
            val fog = (z / 42f).coerceIn(0f, 1f).pow(0.8f)
            val colour = lerp(lerp(scene.near, scene.far, fog), scene.low, fog * haze)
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
            // A new ridge fades in over about 9 s instead of popping up.
            val appear = if (still) 1f else ((42f - z) / 8f).coerceIn(0f, 1f)
            drawPath(
                ridge,
                Brush.verticalGradient(
                    listOf(colour, lerp(colour, scene.low, 0.5f)),
                    startY = horizon + 0.8f * k, endY = horizon + 2.8f * k,
                ),
                alpha = appear,
            )
            n -= spacing
        }
    }
}
