package com.example.games

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

internal enum class Phase { IDLE, SCRAMBLING, READY, SOLVING, SOLVED }

private const val QUARTER = (PI / 2).toFloat()

/** Home view: top, front and right faces. */
private fun homeRotation(): FloatArray {
    val columns = List(3) { i ->
        rotate(rotate(FloatArray(3).also { it[i] = 1f }, 1, -0.62f), 0, 0.49f)
    }
    return floatArrayOf(
        columns[0][0], columns[1][0], columns[2][0],
        columns[0][1], columns[1][1], columns[2][1],
        columns[0][2], columns[1][2], columns[2][2],
    )
}

private fun easeOutBack(t: Float): Float {
    val x = t - 1
    return 1 + 2.4f * x * x * x + 1.4f * x * x
}

private fun easeInOut(t: Float) = if (t < 0.5f) 4 * t * t * t else 1 - (-2 * t + 2).pow(3) / 2

private class Tween(
    val start: Long,
    val length: Long,
    val step: (Float) -> Unit,
    val done: (Long) -> Unit,
)

/** Everything about the cube that is not drawing on screen: view, fingers, turns, timer and records. */
internal class CubeController(size: Int = 3) {
    var cube = CubeState(size)
        private set
    val size get() = cube.n
    var rotation = homeRotation()
        private set
    var phase = Phase.IDLE
        private set
    private var history = listOf<Turn>() // turns since solved, for Solutions
    private var undoStack = listOf<Turn>()
    var moves = 0
        private set
    var startedAt = 0L
        private set
    var finalMs = 0L
        private set
    var assisted = false
        private set
    var guide = false
        private set
    private val times = mutableMapOf<Int, List<Long>>()
    private val bests = mutableMapOf<Int, Long>()

    var width = 0f
    var height = 0f

    /** The layer being turned and how far. */
    var turning: Turn? = null
        private set
    var angle = 0f
        private set

    /** 0 to 1 while the solve celebration runs, else -1. */
    var celebration = -1f
        private set
    /** 0 to 1 while the cube reassembles, else -1. */
    var burst = -1f
        private set
    private var burstReset = false

    private var tween: Tween? = null
    private var queue = ArrayDeque<Turn>()
    private var queueDone: (() -> Unit)? = null
    private var lastFrame = 0L
    private var lastTouch = 0L
    private var velocityX = 0f
    private var velocityY = 0f

    var onTurn: () -> Unit = {}
    var onSolved: () -> Unit = {}
    /** Called when something worth saving or showing changed. */
    var onChange: () -> Unit = {}

    val busy get() = phase == Phase.SCRAMBLING || burst >= 0f
    val best get() = bests[size]
    val ao5 get() = averageOf(times[size].orEmpty(), 5)
    val ao12 get() = averageOf(times[size].orEmpty(), 12)
    val solves get() = times[size].orEmpty().size
    val canUndo get() = !busy && phase != Phase.SOLVED && undoStack.isNotEmpty()
    val hint get() = if (guide && !busy && phase != Phase.SOLVED) history.lastOrNull()?.inverse else null

    fun camera() = Camera(size, width, height, rotation)

    // ---- actions ---------------------------------------------------------

    fun startScramble(now: Long, random: Random = Random.Default) {
        if (busy) return
        finishTween(now)
        if (!cube.isSolved()) {
            reassemble(now) { startScramble(it, random) }
            return
        }
        clearAttempt()
        phase = Phase.SCRAMBLING
        queue = ArrayDeque(scramble(size, random))
        queueDone = {
            phase = Phase.READY
            assisted = guide
            onChange()
        }
        onChange()
    }

    fun reset(now: Long) {
        if (busy) return
        finishTween(now)
        reassemble(now) {}
    }

    fun setSize(n: Int, now: Long) {
        if (busy || n == size) return
        finishTween(now)
        cube = CubeState(n)
        clearAttempt()
        reassemble(now) {}
    }

    fun undo(now: Long) {
        if (!canUndo || turning != null) return
        val turn = undoStack.last().inverse
        undoStack = undoStack.dropLast(1)
        if (phase == Phase.SOLVING) moves++
        animate(turn, 0f, turn.dir * QUARTER, now, 170) { finish(turn, it) }
    }

    fun toggleGuide() {
        if (busy || phase == Phase.SOLVED) return
        guide = !guide
        if (guide && (phase == Phase.READY || phase == Phase.SOLVING)) assisted = true
        onChange()
    }

    private fun clearAttempt() {
        phase = Phase.IDLE
        history = emptyList()
        undoStack = emptyList()
        moves = 0
        finalMs = 0L
        assisted = false
        celebration = -1f
    }

    /** The pieces burst apart and fly back as a solved cube. */
    private fun reassemble(now: Long, then: (Long) -> Unit) {
        clearAttempt()
        burstReset = false
        burst = 0f
        tween = Tween(now, 900, { k ->
            burst = k
            // Swapped at the widest point, where it cannot be seen.
            if (k >= 0.4f && !burstReset) {
                burstReset = true
                cube = CubeState(size)
            }
        }) {
            burst = -1f
            onChange()
            then(it)
        }
        onChange()
    }

    /** How far cubie [index] is from home during the burst. */
    fun spread(index: Int): Float {
        val delay = (index * 37 % 17) / 17f * 0.12f
        return if (burst < 0.4f) easeInOut((burst / 0.4f).coerceIn(0f, 1f))
        else (1 - ((burst - 0.4f - delay) / 0.45f).coerceIn(0f, 1f)).pow(3)
    }

    private fun animate(turn: Turn, from: Float, to: Float, now: Long, length: Long, done: (Long) -> Unit) {
        turning = turn
        angle = from
        tween = Tween(now, length, { angle = from + (to - from) * easeOutBack(it) }) {
            turning = null
            angle = 0f
            done(it)
        }
    }

    private fun finishTween(now: Long) {
        val current = tween ?: return
        tween = null
        current.step(1f)
        current.done(now)
    }

    /** A turn has landed: update the cube and see whether it is solved. */
    private fun finish(turn: Turn, now: Long) {
        cube.apply(turn)
        history = pushTurn(history, turn)
        val solved = cube.isSolved()
        if (solved) history = emptyList()
        if (solved && phase == Phase.SOLVING) {
            phase = Phase.SOLVED
            finalMs = now - startedAt
            undoStack = emptyList()
            if (!assisted) {
                times[size] = (times[size].orEmpty() + finalMs).takeLast(100)
                bests[size] = minOf(bests[size] ?: finalMs, finalMs)
            }
            celebration = 0f
            tween = Tween(now, 1600, { celebration = it }) { celebration = -1f }
            onSolved()
        }
        onChange()
    }

    // ---- fingers ---------------------------------------------------------

    private class Hit(val point: FloatArray, val axis: Int, val sign: Int)

    private class Drag(
        val turn: Turn, val startX: Float, val startY: Float,
        val dirX: Float, val dirY: Float, val pxPerRadian: Float, val sense: Int,
    ) {
        var speed = 0f
        var lastAngle = 0f
        var lastTime = 0L
    }

    private var hit: Hit? = null
    private var drag: Drag? = null
    private var orbiting = false
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f

    /** Where a touch at [x], [y] meets the cube, if it does. */
    private fun pick(x: Float, y: Float): Hit? {
        val camera = camera()
        // The screen point on the plane through the cube's centre, then a ray from the eye to it.
        val origin = camera.project(floatArrayOf(0f, 0f, 0f))
        val scale = minOf(width, height) / (size * 1.85f)
        val eye = camera.eye
        val target = timesTransposed(rotation, floatArrayOf((x - origin[0]) / scale, (origin[1] - y) / scale, 0f))
        val ray = FloatArray(3) { target[it] - eye[it] }
        val half = size / 2f
        var near = 0f
        var far = Float.MAX_VALUE
        var axis = 0
        for (i in 0..2) {
            if (abs(ray[i]) < 1e-6f) {
                if (abs(eye[i]) > half) return null
                continue
            }
            val a = (-half - eye[i]) / ray[i]
            val b = (half - eye[i]) / ray[i]
            if (minOf(a, b) > near) {
                near = minOf(a, b)
                axis = i
            }
            far = minOf(far, maxOf(a, b))
        }
        if (near <= 0f || near > far) return null
        val point = FloatArray(3) { eye[it] + ray[it] * near }
        return Hit(point, axis, if (point[axis] > 0) 1 else -1)
    }

    fun down(x: Float, y: Float, now: Long) {
        lastTouch = now
        velocityX = 0f
        velocityY = 0f
        downX = x
        downY = y
        lastX = x
        lastY = y
        // A quick next turn lands the one still snapping, or ends the celebration.
        if ((turning != null || celebration >= 0f) && !busy) finishTween(now)
        hit = if (busy) null else pick(x, y)
        orbiting = hit == null
        drag = null
    }

    fun move(x: Float, y: Float, now: Long) {
        lastTouch = now
        val dx = x - lastX
        val dy = y - lastY
        lastX = x
        lastY = y
        if (orbiting) {
            val k = 4.2f / minOf(width, height).coerceAtLeast(1f)
            orbit(dx * k, dy * k)
            velocityX = velocityX * 0.5f + dx * k * 30f
            velocityY = velocityY * 0.5f + dy * k * 30f
            return
        }
        val start = hit ?: return
        val current = drag ?: run {
            if (hypot(x - downX, y - downY) < minOf(width, height) * 0.02f) return
            startDrag(start, x - downX, y - downY)?.also { drag = it } ?: return
        }
        val along = (x - current.startX) * current.dirX + (y - current.startY) * current.dirY
        angle = (current.sense * along / current.pxPerRadian).coerceIn(-QUARTER * 1.12f, QUARTER * 1.12f)
        turning = current.turn
        val dt = (now - current.lastTime).coerceAtLeast(1)
        current.speed = current.speed * 0.6f + (angle - current.lastAngle) / dt * 0.4f
        current.lastAngle = angle
        current.lastTime = now
    }

    /** Picks the layer from the direction of the first bit of the swipe. */
    private fun startDrag(start: Hit, dx: Float, dy: Float): Drag? {
        val camera = camera()
        val from = camera.project(start.point)
        var bestAxis = -1
        var bestScore = 0f
        var screenX = 0f
        var screenY = 0f
        for (t in 0..2) {
            if (t == start.axis) continue
            val to = camera.project(FloatArray(3) { start.point[it] + if (it == t) 1f else 0f })
            val x = to[0] - from[0]
            val y = to[1] - from[1]
            val length = sqrt(x * x + y * y).coerceAtLeast(1e-3f)
            val score = abs(dx * x + dy * y) / length
            if (bestAxis < 0 || score > bestScore) {
                bestAxis = t
                bestScore = score
                screenX = x
                screenY = y
            }
        }
        if (bestAxis < 0) return null
        val pixelsPerUnit = sqrt(screenX * screenX + screenY * screenY).coerceAtLeast(1e-3f)
        // The turn axis is (face normal) x (swipe direction).
        val axis = 3 - start.axis - bestAxis
        val sense = if ((start.axis + 1) % 3 == bestAxis) start.sign else -start.sign
        val layer = (start.point[axis] + size / 2f).toInt().coerceIn(0, size - 1)
        val radial = start.point.copyOf().also { it[axis] = 0f }
        val radius = sqrt(radial.sumOf { (it * it).toDouble() }.toFloat()).coerceAtLeast(0.9f)
        return Drag(
            Turn(axis, layer, 1), downX, downY, screenX / pixelsPerUnit, screenY / pixelsPerUnit,
            pixelsPerUnit * radius, sense,
        )
    }

    fun up(now: Long) {
        lastTouch = now
        val current = drag
        drag = null
        hit = null
        if (orbiting) {
            orbiting = false
            return
        }
        if (current == null) return
        val flicked = abs(current.speed) > 0.002f && abs(angle) > 0.08f && current.speed * angle > 0
        val commit = if (abs(angle) > QUARTER * 0.28f || flicked) {
            if (angle > 0) 1 else -1
        } else 0
        val turn = current.turn.copy(dir = if (commit == 0) 1 else commit)
        val length = 110 + (110 * abs(commit * QUARTER - angle) / QUARTER).toLong()
        if (commit != 0) {
            if (phase == Phase.READY) {
                phase = Phase.SOLVING
                startedAt = now
            }
            if (phase == Phase.SOLVED) clearAttempt()
            if (phase == Phase.SOLVING) moves++
            undoStack = (undoStack + turn).takeLast(400)
            onTurn()
        }
        animate(turn, angle, commit * QUARTER, now, length) { if (commit != 0) finish(turn, it) }
        onChange()
    }

    private fun orbit(yaw: Float, pitch: Float) {
        val columns = List(3) { i ->
            rotate(rotate(floatArrayOf(rotation[i], rotation[3 + i], rotation[6 + i]), 1, yaw), 0, pitch)
        }
        rotation = floatArrayOf(
            columns[0][0], columns[1][0], columns[2][0],
            columns[0][1], columns[1][1], columns[2][1],
            columns[0][2], columns[1][2], columns[2][2],
        )
    }

    // ---- time ------------------------------------------------------------

    /** Advances animations. True when the picture changed. */
    fun update(now: Long): Boolean {
        val dt = if (lastFrame == 0L) 0f else ((now - lastFrame) / 1000f).coerceIn(0f, 0.05f)
        lastFrame = now
        var changed = false

        val current = tween
        if (current != null) {
            val k = ((now - current.start).toFloat() / current.length).coerceIn(0f, 1f)
            current.step(k)
            if (k >= 1f) {
                if (tween === current) tween = null
                current.done(now)
            }
            changed = true
        }
        if (tween == null && queue.isNotEmpty()) {
            val turn = queue.removeFirst()
            animate(turn, 0f, turn.dir * QUARTER, now, if (size == 3) 85 else 55) {
                cube.apply(turn)
                history = pushTurn(history, turn)
            }
            changed = true
        } else if (tween == null && queueDone != null) {
            queueDone?.invoke()
            queueDone = null
            changed = true
        }

        if (hit == null && !orbiting) {
            if (abs(velocityX) + abs(velocityY) > 0.05f) {
                orbit(velocityX * dt, velocityY * dt)
                val decay = 0.03f.pow(dt)
                velocityX *= decay
                velocityY *= decay
                changed = true
            } else if ((phase == Phase.IDLE || phase == Phase.SOLVED) && now - lastTouch > 4000) {
                orbit(dt * 0.16f, 0f)
                changed = true
            }
        }
        if (celebration >= 0f) orbit((2 * PI).toFloat() * (easeInOut(celebration) - easeInOut((celebration - dt / 1.6f).coerceAtLeast(0f))), 0f)
        if (hint != null) changed = true // the arrow keeps moving
        return changed
    }

    /** A wave of light across the colours after a solve. */
    fun glow(sticker: Sticker): Float {
        if (celebration < 0f) return 0f
        val local = ((celebration * 1.6f - sticker.color * 0.1f) / 0.7f).coerceIn(0f, 1f)
        return 0.5f * sin(PI.toFloat() * local)
    }

    // ---- saving ----------------------------------------------------------

    fun save(): Map<String, String> = buildMap {
        put("size", "${cube.n}")
        put("history", encodeTurns(history))
        // A scramble cut short is saved as plain play.
        val saved = if (phase == Phase.SCRAMBLING) Phase.IDLE else phase
        put("attempt", "${saved.name};$startedAt;$moves;$assisted;$guide;$finalMs")
        for (n in 3..5) {
            put("times$n", times[n].orEmpty().joinToString(","))
            put("best$n", bests[n]?.toString().orEmpty())
        }
    }

    fun restore(values: (String) -> String?) {
        val n = values("size")?.toIntOrNull()?.takeIf { it in 3..5 } ?: 3
        cube = CubeState(n)
        history = decodeTurns(values("history").orEmpty(), n)
        history.forEach(cube::apply)
        val parts = values("attempt").orEmpty().split(";")
        if (parts.size == 6) {
            phase = Phase.entries.firstOrNull { it.name == parts[0] } ?: Phase.IDLE
            startedAt = parts[1].toLongOrNull() ?: 0L
            moves = parts[2].toIntOrNull() ?: 0
            assisted = parts[3].toBoolean()
            guide = parts[4].toBoolean()
            finalMs = parts[5].toLongOrNull() ?: 0L
        }
        for (i in 3..5) {
            times[i] = values("times$i").orEmpty().split(",").mapNotNull { it.toLongOrNull() }
            values("best$i")?.toLongOrNull()?.let { bests[i] = it }
        }
    }
}
