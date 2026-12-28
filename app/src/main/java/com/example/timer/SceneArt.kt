package com.example.timer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import kotlin.math.*

/** Paths and buffers kept between frames, so long sessions allocate less. */
internal class SceneScratch {
    val fill = Path()
    val line = Path()
    val heights = FloatArray(RIDGE_STEPS + 1)
}

private const val RIDGE_STEPS = 90

/** Rounded peaks far away; they stay put. */
private fun DrawScope.farPeaks(scratch: SceneScratch, horizon: Float, top: Color, base: Color) {
    val w = size.width
    val h = size.height
    val path = scratch.fill
    path.reset()
    path.moveTo(0f, horizon + 2f)
    for (s in 0..120) {
        val u = s / 15f
        val i = u.toInt()
        val q = 0.5f - 0.5f * cos(PI.toFloat() * (u - i))
        val y = noise(i, 0) + (noise(i + 1, 0) - noise(i, 0)) * q
        path.lineTo(w * s / 120f, horizon - h * (0.03f + y * 0.13f))
    }
    path.lineTo(w, horizon + 2f)
    path.close()
    drawPath(
        path,
        Brush.verticalGradient(0f to top, 0.3f to top, 1f to base, startY = horizon - h * 0.16f, endY = horizon),
    )
}

private fun ridgeHeight(x: Float, n: Int): Float {
    var side = ((abs(x) - 0.6f) / 8f).coerceIn(0f, 1f)
    side = side * side * (3 - 2 * side)
    return side * (1.3f + sin(x * 0.35f + n * 0.19f) * 0.9f + sin(x * 0.6f - n * 0.31f) * 0.2f) +
        sin(x * 0.5f + n * 0.45f) * 0.06f
}

/**
 * Ridges gliding towards the viewer, with the same camera as Dawn hills. [rim] adds a lit crest.
 * [extra] draws on each ridge: index, pixels per world unit, depth, colour and fade-in.
 */
private fun DrawScope.ridges(
    scratch: SceneScratch, time: Float, still: Boolean, horizon: Float,
    near: Color, far: Color, low: Color, haze: Float, rim: Color? = null,
    extra: DrawScope.(Int, Float, Float, Color, Float) -> Unit,
) {
    val w = size.width
    val h = size.height
    val cam = time * 0.9f
    val f = maxOf(w, h) * 0.55f
    val spacing = 14
    var n = ((cam.toInt() / spacing) + 3) * spacing
    while (n > cam) {
        val z = n - cam
        val k = f / z
        val fog = (z / 42f).coerceIn(0f, 1f).pow(0.8f)
        val colour = lerp(lerp(near, far, fog), low, fog * haze)
        for (s in 0..RIDGE_STEPS) {
            val x = (w * s / RIDGE_STEPS - w / 2) / k
            scratch.heights[s] = horizon + (3f - ridgeHeight(x, n)) * k
        }
        val line = scratch.line
        line.reset()
        line.moveTo(0f, scratch.heights[0])
        for (s in 1..RIDGE_STEPS) line.lineTo(w * s / RIDGE_STEPS, scratch.heights[s])
        val body = scratch.fill
        body.reset()
        body.moveTo(0f, h)
        for (s in 0..RIDGE_STEPS) body.lineTo(w * s / RIDGE_STEPS, scratch.heights[s])
        body.lineTo(w, h)
        body.close()
        val appear = if (still) 1f else ((42f - z) / 8f).coerceIn(0f, 1f)
        val crest = if (rim == null) colour else lerp(colour, rim, 0.52f * (1f - fog * 0.3f))
        val foot = if (rim == null) lerp(colour, low, 0.18f) else lerp(colour, Color(0xFF01030A), 0.5f * (1f - fog))
        drawPath(
            body,
            Brush.verticalGradient(listOf(crest, foot), startY = horizon + 0.8f * k, endY = horizon + 2.8f * k),
            alpha = appear,
        )
        if (rim != null) {
            drawPath(line, lerp(colour, rim, 0.6f * (1f - fog * 0.5f)), alpha = appear, style = Stroke(1.5.dp.toPx()))
        }
        extra(n, k, z, colour, appear)
        n -= spacing
    }
}

private fun DrawScope.halo(centre: Offset, radius: Float, colour: Color, strength: Float = 0.44f) {
    drawCircle(
        Brush.radialGradient(
            listOf(colour.copy(alpha = strength), colour.copy(alpha = 0f)), center = centre, radius = radius,
        ),
        radius, centre,
    )
}

internal fun DrawScope.drawMountainDawn(
    scratch: SceneScratch, scene: Scene, time: Float, still: Boolean, horizon: Float, sun: Offset,
) {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(listOf(scene.top, scene.low), endY = horizon))
    drawRect(lerp(scene.far, scene.low, 0.7f), Offset(0f, horizon))
    val r = minOf(w, h) * 0.055f
    clipRect(bottom = horizon) {
        halo(sun, r * 6f, scene.orb)
        drawCircle(scene.orb, r, sun)
    }
    farPeaks(scratch, horizon, lerp(scene.far, scene.low, 0.25f), lerp(scene.far, scene.low, 0.7f))
    val mist = Color(0xFFFBE3D5)
    ridges(scratch, time, still, horizon, scene.near, scene.far, scene.low, 0.2f) { n, k, z, _, appear ->
        // Mist rides with every other ridge.
        if (n % 28 == 0 && z >= 4f) {
            val centre = Offset(w / 2 + sin(time * 0.15f + n) * w * 0.12f, horizon + 2.7f * k)
            scale(1f, 0.09f, pivot = centre) { halo(centre, w * 0.55f, mist, 0.5f * appear) }
        }
    }
}

internal fun DrawScope.drawMoonlitNight(
    scratch: SceneScratch, scene: Scene, time: Float, still: Boolean, horizon: Float, moon: Offset,
) {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(0f to scene.top, 0.45f to Color(0xFF101A3A), 1f to Color(0xFF263A70), endY = horizon))
    drawRect(scene.low, Offset(0f, horizon))
    repeat(110) { i ->
        val a = 0.35f + 0.6f * abs(sin(time * (0.4f + noise(i, 3)) + i * 2))
        val radius = if (i % 11 == 0) 2.2.dp.toPx() else 1.1.dp.toPx()
        drawCircle(Color.White.copy(alpha = a), radius, Offset(noise(i, 1) * w, noise(i, 2) * horizon * 0.85f))
    }
    // A full moon with a few soft craters.
    val r = minOf(w, h) * 0.055f
    clipRect(bottom = horizon) {
        halo(moon, r * 4f, scene.orb)
        drawCircle(scene.orb, r, moon)
        val crater = Color(0x55DCD8C6)
        drawCircle(crater, r * 0.24f, moon + Offset(-0.32f * r, -0.22f * r))
        drawCircle(crater, r * 0.3f, moon + Offset(0.28f * r, 0.12f * r))
        drawCircle(crater, r * 0.16f, moon + Offset(-0.08f * r, 0.46f * r))
        drawCircle(crater, r * 0.12f, moon + Offset(0.34f * r, -0.42f * r))
    }
    // A shooting star now and then.
    if (!still && time > 14f) {
        val cycle = ((time - 14f) / 28f).toInt()
        val u = (time - 14f - cycle * 28f - noise(cycle, 4) * 10f) / 1.1f
        if (u >= 0f && u < 1f) {
            val from = Offset(w * (0.75f - 0.45f * u), h * (0.08f + 0.2f * u))
            val to = from + Offset(w * 0.12f, -h * 0.055f)
            drawLine(
                Brush.linearGradient(listOf(Color.White.copy(alpha = 1f - u), Color.Transparent), from, to),
                from, to, 2.5.dp.toPx(),
            )
        }
    }
    farPeaks(scratch, horizon, Color(0xFF2B3D72), scene.low)
    ridges(
        scratch, time, still, horizon, scene.near, scene.far, scene.low, 0.2f, rim = Color(0xFF8FABF0),
    ) { n, k, _, colour, appear ->
        // A few rounded trees stand on each ridge.
        val half = w / 2 / k + 1f
        val tint = lerp(colour, Color(0xFF01030A), 0.3f)
        val tree = scratch.fill
        for (i in floor(-half / 2).toInt() until ceil(half / 2).toInt()) {
            val x = i * 2f + noise(i, n) * 1.2f
            if (abs(x) < 2f || noise(i, n + 1) < 0.55f) continue
            val px = w / 2 + x * k
            val base = horizon + (3f - ridgeHeight(x, n)) * k + 0.1f * k
            val s = (0.32f + noise(i, n + 2) * 0.3f) * k
            tree.reset()
            tree.moveTo(px, base - s * 1.5f)
            tree.cubicTo(px + s * 0.3f, base - s * 1.2f, px + s * 0.55f, base, px, base)
            tree.cubicTo(px - s * 0.55f, base, px - s * 0.3f, base - s * 1.2f, px, base - s * 1.5f)
            tree.close()
            drawPath(tree, tint, alpha = appear)
        }
    }
}

private const val NEAR = 0.6f // the camera plane: things pass off screen before they are dropped

/** A night avenue. [lit] runs 0 to 1: windows fade on as it grows. Drawn blurred by the caller. */
internal fun DrawScope.drawCity(
    scratch: SceneScratch, time: Float, still: Boolean, progress: Float, lit: Float,
) {
    val w = size.width
    val h = size.height
    val horizon = h * 0.58f
    val f = maxOf(w, h) * 0.55f
    val cam = time * 0.6f
    val glowing = lit * 0.75f + 0.1f
    val dusk = lerp(Color(0xFFF0A27C), Color(0xFF6A3F7E), progress)
    drawRect(
        Brush.verticalGradient(
            listOf(
                lerp(Color(0xFF4A3A70), Color(0xFF0B0A22), progress),
                lerp(Color(0xFFC4708C), Color(0xFF2C1F50), progress),
                dusk,
            ),
            endY = horizon,
        ),
    )
    val starlight = (progress - 0.3f).coerceAtLeast(0f) * 0.9f
    repeat(70) { i ->
        drawCircle(
            Color(0xFFD9D2EE).copy(alpha = starlight), 1.1.dp.toPx(),
            Offset(noise(i, 7) * w, noise(i, 8) * horizon * 0.6f),
        )
    }
    // Distant skyline and tower.
    val distant = lerp(dusk, Color(0xFF1A1436), 0.5f)
    var x0 = 0f
    var block = 0
    while (x0 < w) {
        val bw = (18f + noise(block, 11) * 36f).dp.toPx()
        val bh = h * (0.02f + noise(block, 12) * 0.1f)
        drawRect(distant, Offset(x0, horizon - bh), Size(bw + 1f, bh))
        x0 += bw
        block++
    }
    val tower = h * 0.24f
    val unit = 1.dp.toPx()
    drawRect(distant, Offset(w / 2 - 3 * unit, horizon - tower), Size(6 * unit, tower))
    drawRect(distant, Offset(w / 2 - 11 * unit, horizon - tower * 0.72f), Size(22 * unit, tower * 0.08f))
    drawCircle(Color(0xFFB9606C), 3 * unit, Offset(w / 2, horizon - tower))

    drawRect(Color(0xFF120F26), Offset(0f, horizon))
    fun at(x: Float, y: Float, z: Float) = Offset(w / 2 + x * f / z, horizon + (3f - y) * f / z)
    fun quad(colour: Color, a: Offset, b: Offset, c: Offset, d: Offset, alpha: Float = 1f) {
        val path = scratch.fill
        path.reset()
        path.moveTo(a.x, a.y)
        path.lineTo(b.x, b.y)
        path.lineTo(c.x, c.y)
        path.lineTo(d.x, d.y)
        path.close()
        drawPath(path, colour, alpha = alpha)
    }
    fun on(threshold: Float) = ((glowing - threshold) / 0.06f).coerceIn(0f, 1f)

    quad(Color(0xFF1D1A38), at(-2.4f, 0f, 60f), at(2.4f, 0f, 60f), at(2.4f, 0f, 1f), at(-2.4f, 0f, 1f))
    var dash = (cam / 3f).toInt() + 14
    while (dash * 3 > cam - 1f) {
        val real = dash * 3 - cam
        if (real + 1.2f > NEAR) {
            val z = maxOf(real, NEAR)
            quad(
                Color(0xFF8D86B0), at(-0.05f, 0f, real + 1.2f), at(0.05f, 0f, real + 1.2f),
                at(0.05f, 0f, z), at(-0.05f, 0f, z),
            )
        }
        dash--
    }

    // Blocks, far to near.
    var n = (cam / 5f).toInt() + 10
    while (n * 5 > cam - 4f) {
        val real = n * 5 - cam
        val z = maxOf(real, NEAR)
        val back = real + 4f
        val fog = ((z - 6f) / 40f).coerceIn(0f, 1f)
        val alpha = if (still) 1f else ((50f - z) / 8f).coerceIn(0f, 1f)
        if (back > NEAR) for (side in intArrayOf(-1, 1)) {
            val id = n * 2 + if (side > 0) 1 else 0
            val x = side * (2.8f + noise(id, 1) * 0.9f)
            val out = x + side * (2.5f + noise(id, 2) * 3f)
            val high = 2.6f + noise(id, 3).pow(1.5f) * 6f
            val rows = ceil((high - 1f) / 0.7f).toInt()
            quad(
                lerp(Color(0xFF241C48), dusk, fog * 0.8f),
                at(x, 0f, z), at(x, high, z), at(x, high, back), at(x, 0f, back), alpha,
            )
            val window = lerp(Color(0xFFFFCF7A), dusk, fog * 0.6f)
            val k = f / z
            if (real > NEAR) {
                quad(
                    lerp(Color(0xFF15112C), dusk, fog * 0.8f),
                    at(x, 0f, z), at(x, high, z), at(out, high, z), at(out, 0f, z), alpha,
                )
                val cool = lerp(Color(0xFF9FD4FF), dusk, fog * 0.6f)
                val columns = (abs(out - x) / 0.6f).toInt()
                for (row in 0 until rows) for (col in 0 until columns) {
                    val seed = id * 97 + row * 13 + col
                    val level = on(noise(seed, 4))
                    if (level == 0f) continue
                    val p = at(x + side * (0.25f + col * 0.6f), high - 0.45f - row * 0.7f, z)
                    if (p.x < -k || p.x > w + k) continue
                    drawRect(
                        if (noise(seed, 5) > 0.85f) cool else window,
                        Offset(if (side < 0) p.x - 0.28f * k else p.x, p.y), Size(0.28f * k, 0.34f * k),
                        alpha = alpha * level * 0.5f,
                    )
                }
            }
            // Lit edges along the street side.
            val z0 = maxOf(real + 0.6f, NEAR)
            val z1 = real + 2.8f
            if (z1 > z0) for (row in 0 until rows) {
                val level = on(noise(id * 53 + row, 6) / 0.8f)
                if (level == 0f) continue
                val y = high - 0.45f - row * 0.7f
                quad(window, at(x, y, z0), at(x, y, z1), at(x, y - 0.22f, z1), at(x, y - 0.22f, z0), alpha * level * 0.5f)
            }
            // Street lamp.
            if (real > NEAR) {
                val lamp = at(side * 2.45f, 1.5f, z)
                val foot = at(side * 2.45f, 0f, z)
                drawRect(Color(0xFF0C0A1C), Offset(lamp.x - 0.02f * k, lamp.y), Size(0.04f * k, foot.y - lamp.y), alpha = alpha)
                halo(lamp, 0.45f * k, Color(0xFFFFCF7A), 0.22f * alpha)
                drawCircle(Color(0xFFFFE6B8), 0.045f * k, lamp, alpha = alpha * 0.5f)
            }
        }
        n--
    }

    // Slow traffic: headlights approach on the left, tail lights leave on the right.
    repeat(4) { i ->
        val left = i % 2 == 0
        val travel = (if (left) -time * 2.2f else time * 1.4f) + i * 9.7f
        val z = 0.4f + travel.mod(40f)
        val k = f / z
        val fade = ((40f - z) / 8f).coerceIn(0f, 1f) * 0.45f
        for (dx in floatArrayOf(-0.22f, 0.22f)) {
            val c = at((if (left) -1.1f else 1.1f) + dx, 0.3f, z)
            halo(c, 0.25f * k, if (left) Color(0xFFFFF4D0) else Color(0xFFFF4D5E), 0.44f * fade)
            drawCircle(if (left) Color(0xFFFFFAF0) else Color(0xFFFF6B6B), 0.045f * k, c, alpha = fade)
        }
    }
}
