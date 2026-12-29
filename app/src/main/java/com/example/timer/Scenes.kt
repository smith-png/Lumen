package com.example.timer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import kotlin.math.*

internal enum class Scene(
    val label: String, val top: Color, val low: Color, val orb: Color, val near: Color, val far: Color,
) {
    OFF("None", Color.Black, Color.Black, Color.Black, Color.Black, Color.Black),
    DAWN("Dawn hills", Color(0xFF4F8FA8), Color(0xFFF6DFA6), Color(0xFFFFF3C4), Color(0xFF1F4A38), Color(0xFF4F8A84)),
    DUSK("Desert dusk", Color(0xFF241C62), Color(0xFFF59A66), Color(0xFFFFD27A), Color(0xFF26165A), Color(0xFF9A5C9E)),
    // The saved choice is an ordinal: only ever add at the end.
    MOUNTAIN("Mountain dawn", Color(0xFFE9B7B0), Color(0xFFF4C9A8), Color(0xFFFFF0C4), Color(0xFF353A5C), Color(0xFFA98AA6)),
    NIGHT("Moonlit night", Color(0xFF0A1130), Color(0xFF1D2C58), Color(0xFFF3EFD9), Color(0xFF060C22), Color(0xFF3A508C)),
    CITY("City skyline", Color(0xFF4A3A70), Color(0xFFF0A27C), Color.Transparent, Color(0xFF141028), Color(0xFF553A6E)),
    OCEAN("Ocean sunset", Color(0xFF7B5A92), Color(0xFFF6A466), Color(0xFFFFE3A0), Color(0xFF2C3570), Color(0xFF8A5A78)),
    AURORA("Aurora night", Color(0xFF07102C), Color(0xFF173258), Color(0xFFF3EFD9), Color(0xFF070F22), Color(0xFF3CE1BE)),
    RAIN("Rainforest", Color(0xFF9DB8D6), Color(0xFFE9E4E2), Color.Transparent, Color(0xFF124224), Color(0xFF407A46)),
    PINE("Pine forest", Color(0xFF8FA9CF), Color(0xFFE9E4E2), Color.Transparent, Color(0xFF0A1E1A), Color(0xFF34504E)),
    CHERRY("Cherry blossom", Color(0xFF9DB8D6), Color(0xFFE9E4E2), Color.Transparent, Color(0xFF7F9262), Color(0xFFE2B3BF)),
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
        // Translucent chip colours keep controls readable over the darker ground.
        Scene.MOUNTAIN -> lightColorScheme(
            primary = Color(0xFF4B3F86), tertiary = Color(0xFF7A3F5E), onSurface = Color(0xFF2D2748),
            onSurfaceVariant = Color(0xFF453E63), surfaceContainerLow = Color(0x9EFFFFFF),
            surfaceContainer = Color(0xC7FFF4F0), surfaceContainerHigh = Color(0xB8FFFFFF),
            surfaceContainerHighest = Color(0xFFE8D0CE), secondaryContainer = Color(0xFFE4D9F2),
            outlineVariant = Color(0x592D2748),
        )
        Scene.NIGHT -> darkColorScheme(
            primary = Color(0xFFB9C2FF), onPrimary = Color(0xFF1C1740), tertiary = Color(0xFF9FD4FF),
            surfaceContainerLow = Color(0x8C0E102C), surfaceContainer = Color(0xC7161D44),
            surfaceContainerHigh = Color(0xB31F2757), secondaryContainer = Color(0xFF2E3870),
            onSurface = Color(0xFFEEF0FF), outlineVariant = Color(0x4DFFFFFF),
        )
        Scene.CITY -> darkColorScheme(
            primary = Color(0xFFFFCF7A), onPrimary = Color(0xFF1C1740), tertiary = Color(0xFF9FD4FF),
            surfaceContainerLow = Color(0x8C141028), surfaceContainer = Color(0xC71D1840),
            surfaceContainerHigh = Color(0xB32A2352), secondaryContainer = Color(0xFF3D3268),
            onSurface = Color(0xFFFBEEE2), outlineVariant = Color(0x4DFFFFFF),
        )
        Scene.OCEAN -> darkColorScheme(
            primary = Color(0xFFFFD58A), onPrimary = Color(0xFF261A4A), tertiary = Color(0xFFFFB3A0),
            surfaceContainerLow = Color(0x8C1D1A44), surfaceContainer = Color(0xC71D1A44),
            surfaceContainerHigh = Color(0xB32A2555), secondaryContainer = Color(0xFF3D3670),
            onSurface = Color(0xFFFFF3E6), outlineVariant = Color(0x4DFFFFFF),
        )
        // These follow the time of day, so the ink follows the sky.
        Scene.AURORA, Scene.RAIN, Scene.PINE, Scene.CHERRY -> if (natureDay) lightColorScheme(
            primary = Color(0xFF4B3F86), onSurface = Color(0xFF2D1F3D), onSurfaceVariant = Color(0xFF3F3352),
            surfaceContainerLow = Color(0xB8FFFFFF), surfaceContainer = Color(0xD9FFF8F4), outlineVariant = Color(0x592D1F3D),
        ) else darkColorScheme(
            primary = Color(0xFFFFCF7A), onPrimary = Color(0xFF1C1740), onSurface = Color(0xFFFFF5EA),
            surfaceContainerLow = Color(0x9E161230), surfaceContainer = Color(0xD9161230), outlineVariant = Color(0x4DFFFFFF),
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
        CompositionLocalProvider(
            LocalContentColor provides eased.onSurface, content = content,
        )
    }
}

internal fun noise(a: Int, b: Int): Float {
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
    clock: Boolean = false, // the nature scenes use different skies for the clock
    thumbnail: Boolean = false, // a small preview must not change the screen's day or night colours
) {
    if (scene >= Scene.AURORA) {
        NatureBackground(scene, progress, clock, still, modifier, thumbnail)
        return
    }
    var time by remember { mutableFloatStateOf(0f) }
    // The sun is read every frame, so it moves evenly. After a reset it sets, then rises from the start.
    val target by rememberUpdatedState(progress)
    var shown by remember { mutableFloatStateOf(progress()) }
    var dip by remember { mutableFloatStateOf(0f) } // 0 is in the sky, 1 is below the hills
    var lit by remember { mutableFloatStateOf(progress().coerceIn(0f, 1f)) } // city windows, eased
    val scratch = remember { SceneScratch() }
    LaunchedEffect(still, scene) {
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
            lit += (goal - lit) * (step * 0.8f).coerceAtMost(1f)
            if (abs(goal - previous) > 0.01f) jumping = true
            previous = goal
            if (gap < -0.02f) setting = true
            if (setting) {
                dip = (dip + step / if (scene == Scene.OCEAN) 1.6f else 0.8f).coerceAtMost(1f)
                if (dip == 1f) {
                    shown = goal // moved while out of sight
                    setting = false
                }
            } else {
                dip = (dip - step / if (scene == Scene.OCEAN) 2f else 1.1f).coerceAtLeast(0f)
                // Normal running follows the timer exactly; only jumps are smoothed.
                if (abs(gap) < 0.003f) jumping = false
                shown = if (jumping) shown + gap * (1f - exp(-4f * step)) else goal
            }
        }
    }
    // The city is soft, so it does not pull the eye. Blur needs Android 12; older versions stay sharp.
    val canvas = if (scene == Scene.CITY) modifier.blur(2.dp) else modifier
    Canvas(canvas) {
        val w = size.width
        val h = size.height
        if (scene == Scene.CITY) {
            val p = if (still) target().coerceIn(0f, 1f) else shown
            drawCity(scratch, time, still, p, if (still) p else lit)
            return@Canvas
        }
        if (scene == Scene.OCEAN) {
            val p = if (still) target().coerceIn(0f, 1f) else shown
            // Setting takes the sun fully under and the sky to night; rising reverses it.
            val eased = dip * dip * (3f - 2f * dip)
            drawOcean(time, p + (1.25f - p) * eased, p + (1f - p) * eased, lift())
            return@Canvas
        }
        if (scene == Scene.MOUNTAIN || scene == Scene.NIGHT) {
            val p = if (still) target().coerceIn(0f, 1f) else shown
            val ground = h * 0.55f
            val r = minOf(w, h) * 0.055f
            val mountain = scene == Scene.MOUNTAIN
            val x = w * if (mountain) 0.14f + 0.48f * p else 0.1f + 0.8f * p
            val path = if (mountain) ground - p * (ground - h * 0.14f)
                else ground - sin(PI.toFloat() * (0.08f + 0.84f * p)) * (ground - h * 0.13f)
            val y = path + (h * 0.12f - path) * lift()
            val eased = dip * dip * (3f - 2f * dip)
            val orb = Offset(x, y + (ground + r * 3.2f - y) * eased)
            if (mountain) drawMountainDawn(scratch, scene, time, still, ground, orb)
            else drawMoonlitNight(scratch, scene, time, still, ground, orb)
            return@Canvas
        }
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

/** True while the showing nature scene has a light sky. */
internal var natureDay by mutableStateOf(true)

@Composable
private fun NatureBackground(scene: Scene, progress: () -> Float, clock: Boolean, still: Boolean, modifier: Modifier, thumbnail: Boolean = false) {
    val art = remember { NatureArt(0) }
    val rain = remember { RainArt() }
    val park = remember(scene) { ParkArt(scene == Scene.CHERRY) }
    val target by rememberUpdatedState(progress)
    val isClock by rememberUpdatedState(clock)
    var time by remember(scene) { mutableFloatStateOf(0f) }
    var shown by remember(scene) { mutableFloatStateOf(progress().coerceIn(0f, 1f)) }
    LaunchedEffect(scene, still) {
        if (still) return@LaunchedEffect
        val start = withFrameNanos { it }
        var last = start
        while (true) withFrameNanos { frame ->
            val step = ((frame - last) / 1e9f).coerceIn(0f, 0.05f)
            last = frame
            time = (frame - start) / 1e9f
            var gap = target().coerceIn(0f, 1f) - shown
            if (isClock && abs(gap) > 0.5f) gap -= sign(gap) // the short way round midnight
            shown += gap * (1f - exp(-2.5f * step)) // reset and jumps glide
            if (isClock) shown = (shown + 1f) % 1f
        }
    }
    Canvas(modifier) {
        val p = if (still) target().coerceIn(0f, 1f) else shown
        val t = time // read here, so each frame redraws
        drawIntoCanvas {
            val native = it.nativeCanvas
            native.save()
            native.scale(density, density)
            val wide = size.width / density
            val tall = size.height / density
            val sharp = minOf(density, 2f)
            val day = if (scene == Scene.RAIN) rain.draw(native, wide, tall, sharp, t, p, isClock, still)
                else if (scene == Scene.PINE || scene == Scene.CHERRY) park.draw(native, wide, tall, sharp, t, p, isClock, still)
                else art.draw(native, wide, tall, sharp, t, p, isClock)
            native.restore()
            if (!thumbnail && day != natureDay) natureDay = day
        }
    }
}
