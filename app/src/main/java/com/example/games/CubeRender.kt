package com.example.games

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// Draws the cube with its own small projection: no OpenGL, so it is exact and smooth at any size.
// During a turn the cube is at most three flat slabs, each a convex box, drawn far to near.

/** A filled shape in screen pixels. [color] -1 is the black body, else a face colour. */
internal class CubeShape(val points: FloatArray, val color: Int, val light: Float, val glow: Float = 0f)

internal fun rotate(v: FloatArray, axis: Int, angle: Float): FloatArray {
    val c = cos(angle)
    val s = sin(angle)
    return when (axis) {
        0 -> floatArrayOf(v[0], c * v[1] - s * v[2], s * v[1] + c * v[2])
        1 -> floatArrayOf(c * v[0] + s * v[2], v[1], -s * v[0] + c * v[2])
        else -> floatArrayOf(c * v[0] - s * v[1], s * v[0] + c * v[1], v[2])
    }
}

internal fun times(m: FloatArray, v: FloatArray) = floatArrayOf(
    m[0] * v[0] + m[1] * v[1] + m[2] * v[2],
    m[3] * v[0] + m[4] * v[1] + m[5] * v[2],
    m[6] * v[0] + m[7] * v[1] + m[8] * v[2],
)

/** The inverse of a rotation. */
internal fun timesTransposed(m: FloatArray, v: FloatArray) = floatArrayOf(
    m[0] * v[0] + m[3] * v[1] + m[6] * v[2],
    m[1] * v[0] + m[4] * v[1] + m[7] * v[2],
    m[2] * v[0] + m[5] * v[1] + m[8] * v[2],
)

/** A fixed camera on the z axis; the cube turns in front of it. One cubie is one unit wide. */
internal class Camera(val n: Int, val width: Float, val height: Float, val rotation: FloatArray, zoom: Float = 1f) {
    val distance = n * 5f
    val scale = min(width, height) * zoom / (n * 2f)

    fun project(p: FloatArray): FloatArray {
        val v = times(rotation, p)
        val f = scale * distance / (distance - v[2])
        return floatArrayOf(width / 2 + v[0] * f, height / 2 - v[1] * f)
    }

    /** The camera's position as the cube sees it. */
    val eye get() = timesTransposed(rotation, floatArrayOf(0f, 0f, distance))
}

private const val STICKER = 0.43f
private const val CORNER = 0.13f

private val rounded: List<Pair<Float, Float>> = buildList {
    val inner = STICKER - CORNER
    listOf(Triple(inner, inner, 0), Triple(-inner, inner, 90), Triple(-inner, -inner, 180), Triple(inner, -inner, 270))
        .forEach { (x, y, start) ->
            for (step in 0..4) {
                val a = Math.toRadians(start + step * 22.5).toFloat()
                add(x + CORNER * cos(a) to y + CORNER * sin(a))
            }
        }
}

/** Light from the upper left, in front. */
private fun lightFor(camera: Camera, normal: FloatArray): Float {
    val v = times(camera.rotation, normal)
    return (0.82f + 0.24f * max(0f, -0.36f * v[0] + 0.6f * v[1] + 0.72f * v[2])).coerceAtMost(1.04f)
}

/** One box from [low] to [high] with the stickers that lie on it, moved by [place]. */
private fun box(
    camera: Camera,
    low: FloatArray,
    high: FloatArray,
    stickers: List<Sticker>,
    place: (FloatArray) -> FloatArray,
    turnNormal: (FloatArray) -> FloatArray,
    glow: (Sticker) -> Float,
    out: MutableList<CubeShape>,
) {
    val eye = camera.eye
    for (axis in 0..2) for (side in intArrayOf(-1, 1)) {
        val u = (axis + 1) % 3
        val v = (axis + 2) % 3
        val normal = FloatArray(3).also { it[axis] = side.toFloat() }
        val corners = listOf(0 to 0, 1 to 0, 1 to 1, 0 to 1).map { (a, b) ->
            val p = FloatArray(3)
            p[axis] = if (side > 0) high[axis] else low[axis]
            p[u] = if (a == 0) low[u] else high[u]
            p[v] = if (b == 0) low[v] else high[v]
            place(p)
        }
        val facing = turnNormal(normal)
        val toEye = FloatArray(3) { eye[it] - corners[0][it] }
        if (facing[0] * toEye[0] + facing[1] * toEye[1] + facing[2] * toEye[2] <= 0f) continue

        val light = lightFor(camera, facing)
        out += CubeShape(corners.flatMap { camera.project(it).toList() }.toFloatArray(), -1, light)
        stickers.forEach { s ->
            if (s.n[axis] != side) return@forEach
            val centre = FloatArray(3) { s.p[it] / 2f + s.n[it] * 0.501f }
            // A sticker inside the cube's surface belongs to another box.
            if (centre[axis] < low[axis] - 0.02f || centre[axis] > high[axis] + 0.02f) return@forEach
            if (centre[u] < low[u] || centre[u] > high[u] || centre[v] < low[v] || centre[v] > high[v]) return@forEach
            val points = rounded.flatMap { (x, y) ->
                val p = centre.copyOf()
                p[u] += x
                p[v] += y
                camera.project(place(p)).toList()
            }.toFloatArray()
            out += CubeShape(points, s.color, light, glow(s))
        }
    }
}

/** Half the width of a cubie's body; the rest is the seam between pieces. */
private const val BODY = 0.488f

/** One piece: its own body and stickers, moved by [place]. */
private fun cubie(
    camera: Camera,
    home: FloatArray,
    stickers: List<Sticker>,
    place: (FloatArray) -> FloatArray,
    turnNormal: (FloatArray) -> FloatArray,
    glow: (Sticker) -> Float,
    out: MutableList<CubeShape>,
) = box(
    camera, FloatArray(3) { home[it] - BODY }, FloatArray(3) { home[it] + BODY },
    stickers, place, turnNormal, glow, out,
)

private fun distance(a: FloatArray, b: FloatArray) =
    (0..2).sumOf { ((a[it] - b[it]) * (a[it] - b[it])).toDouble() }

/** Every cubie that shows, the hidden middle one included so that no seam looks through the cube. */
private fun cubies(cube: CubeState): List<Pair<FloatArray, List<Sticker>>> {
    val byPlace = cube.stickers.groupBy { it.p.joinToString() }
    val steps = (0 until cube.n).map { it * 2 - (cube.n - 1) }
    return steps.flatMap { x ->
        steps.flatMap { y ->
            steps.map { z ->
                floatArrayOf(x / 2f, y / 2f, z / 2f) to byPlace["$x, $y, $z"].orEmpty()
            }
        }
    }
}

/** The whole cube, with layer [turn] rotated by [angle] radians. */
internal fun cubeShapes(
    camera: Camera,
    cube: CubeState,
    turn: Turn? = null,
    angle: Float = 0f,
    glow: (Sticker) -> Float = { 0f },
): List<CubeShape> {
    val n = cube.n
    val half = n / 2f
    val out = mutableListOf<CubeShape>()
    val axis = turn?.axis ?: 0
    // Layers are drawn as far-to-near groups, so a turning one never cuts through its neighbours.
    val ranges = if (turn == null) listOf(0 until n)
    else listOf(0 until turn.layer, turn.layer..turn.layer, turn.layer + 1 until n).filterNot { it.isEmpty() }
    val eye = camera.eye
    val pieces = cubies(cube)
    ranges.sortedByDescending { max(max(-half + it.first - eye[axis], eye[axis] - (-half + it.last + 1)), 0f) }
        .forEach { range ->
            val turning = turn != null && range.first == turn.layer
            val place: (FloatArray) -> FloatArray = if (turning) { p -> rotate(p, axis, angle) } else { p -> p }
            pieces.filter { (home, _) -> (home[axis] + half).toInt() in range }
                .sortedByDescending { (home, _) -> distance(place(home), eye) }
                .forEach { (home, stickers) -> cubie(camera, home, stickers, place, place, glow, out) }
        }
    return out
}

/** The cube taken apart: each cubie pushed outwards by its own [spread] (0 is assembled). */
internal fun burstShapes(camera: Camera, cube: CubeState, spread: (Int) -> Float): List<CubeShape> =
    cubies(cube).filter { it.second.isNotEmpty() }.mapIndexed { index, (home, stickers) ->
        val k = spread(index)
        val centre = FloatArray(3) { home[it] * (1f + k * 0.9f) }
        val place: (FloatArray) -> FloatArray = { p -> FloatArray(3) { p[it] - home[it] + centre[it] } }
        val shapes = mutableListOf<CubeShape>()
        cubie(camera, home, stickers, place, { it }, { 0f }, shapes)
        times(camera.rotation, centre)[2] to shapes
    }.sortedBy { it.first }.flatMap { it.second }

/** Screen points of an arrow curving round the hinted layer, tail first. [progress] 0 to 1 slides it. */
internal fun hintArrow(camera: Camera, turn: Turn, progress: Float): List<FloatArray> {
    val n = camera.n
    val eye = camera.eye
    val u = (turn.axis + 1) % 3
    val v = (turn.axis + 2) % 3
    val middle = atan2(eye[v], eye[u])
    val from = middle + turn.dir * (-1.05f + 0.5f * progress)
    return (0..16).map { step ->
        val p = FloatArray(3)
        p[u] = n * 0.74f
        p[turn.axis] = turn.layer - (n - 1) / 2f
        camera.project(rotate(p, turn.axis, from + turn.dir * 1.6f * step / 16f))
    }
}
