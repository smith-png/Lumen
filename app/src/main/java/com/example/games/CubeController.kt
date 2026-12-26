package com.example.games

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

internal enum class Phase { IDLE, SCRAMBLING, READY, SOLVING, SOLVED }

private const val SIZE = 3
private const val SCRAMBLE_MS = 2500L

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

/** Part way between two view rotations, kept square. */
private fun blend(from: FloatArray, to: FloatArray, t: Float): FloatArray {
    val m = FloatArray(9) { from[it] + (to[it] - from[it]) * t }
    fun row(i: Int) = floatArrayOf(m[3 * i], m[3 * i + 1], m[3 * i + 2])
    fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    fun unit(a: FloatArray): FloatArray {
        val length = sqrt(dot(a, a)).coerceAtLeast(1e-6f)
        return FloatArray(3) { a[it] / length }
    }
    val x = unit(row(0))
    val y = row(1).let { r -> val d = dot(r, x); unit(FloatArray(3) { r[it] - d * x[it] }) }
    val z = floatArrayOf(x[1] * y[2] - x[2] * y[1], x[2] * y[0] - x[0] * y[2], x[0] * y[1] - x[1] * y[0])
    return x + y + z
}

private class Tween(
    val start: Long,
    val length: Long,
    val step: (Float) -> Unit,
    val done: (Long) -> Unit,
)

/** Everything about the cube that is not drawing on screen: view, fingers, turns, timer and records. */
internal class CubeController {
    var cube = CubeState(SIZE)
        private set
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
    var best: Long? = null
        private set
    var kind = ScrambleKind.FULL
        private set
    var pattern = CubePattern.CHECKERBOARD
        private set
    /** False for an easy scramble, whose time is not a record. */
    private var ranked = true
    var zoom = 1f
        private set
    private var recentre: Pair<FloatArray, Long>? = null
    var stage = Stage.CROSS
        private set
    private var solution: Solution? = null
    private var plan = listOf<Turn>()
    private var planned = 0
    private var mistakes = listOf<Turn>()
    /** The lesson in progress and how many of its turns are done. */
    val lesson: Pair<Lesson, Int>?
        get() {
            var left = planned
            solution?.lessons?.forEach { if (left < it.turns.size) return it to left else left -= it.turns.size }
            return null
        }
    val offCourse get() = mistakes.isNotEmpty()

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
    private var lastFrame = 0L
    private var lastTouch = 0L
    private var velocityX = 0f
    private var velocityY = 0f

    var onTurn: () -> Unit = {}
    var onSolved: () -> Unit = {}
    /** Called when something worth saving or showing changed. */
    var onChange: () -> Unit = {}

    val busy get() = phase == Phase.SCRAMBLING || burst >= 0f
    val canUndo get() = !busy && phase != Phase.SOLVED && undoStack.isNotEmpty()
    val hint get() = if (guide && !busy) mistakes.lastOrNull()?.inverse ?: plan.getOrNull(planned) else null

    fun camera() = Camera(SIZE, width, height, rotation, zoom)

    // ---- actions ---------------------------------------------------------

    fun startScramble(now: Long, day: Long, random: Random = Random.Default) {
        if (busy) return
        finishTween(now)
        if (!cube.isSolved()) {
            reassemble(now) { startScramble(it, day, random) }
            return
        }
        clearAttempt()
        phase = Phase.SCRAMBLING
        play(scrambleFor(kind, pattern, day, random, stage), now)
        onChange()
    }

    /** Plays a scramble as one even run of turns, timed as a whole so that none waits on a frame. */
    private fun play(turns: List<Turn>, now: Long) {
        var applied = 0
        val length = (turns.size * 220L).coerceAtMost(SCRAMBLE_MS)
        tween = Tween(now, length, { k ->
            val at = k * turns.size
            while (applied < turns.size && applied < at.toInt()) {
                cube.apply(turns[applied])
                history = pushTurn(history, turns[applied])
                applied++
            }
            val next = turns.getOrNull(applied)
            turning = next
            angle = if (next == null) 0f else {
                val part = at - applied
                // Mostly steady, softened a little at each end.
                next.dir * QUARTER * (part + part * part * (3 - 2 * part)) / 2
            }
        }) {
            // A pattern is for looking at, so it does not start the clock.
            phase = if (kind == ScrambleKind.PATTERN) Phase.IDLE else Phase.READY
            ranked = kind != ScrambleKind.EASY && kind != ScrambleKind.PRACTICE
            assisted = guide
            onChange()
        }
    }

    fun choose(next: ScrambleKind) {
        if (busy) return
        kind = next
        onChange()
    }

    fun choose(next: CubePattern) {
        if (busy) return
        pattern = next
        onChange()
    }

    fun choose(next: Stage) {
        if (busy) return
        stage = next
        onChange()
    }

    fun zoomBy(factor: Float) {
        zoom = (zoom * factor).coerceIn(0.7f, 1.3f)
        onChange()
    }

    /** Turns the view back to where it started. */
    fun recentre(now: Long) {
        velocityX = 0f
        velocityY = 0f
        lastTouch = now
        val target = home()
        // A half turn has no middle to glide through, so it jumps.
        if ((0..8).sumOf { (rotation[it] * target[it]).toDouble() } < -0.5) rotation = target
        else recentre = rotation.copyOf() to now
    }

    /** The starting view, with white underneath while a lesson is on. */
    private fun home(): FloatArray {
        val view = homeRotation()
        val frame = solution?.frame ?: return view
        return FloatArray(9) { i -> (0..2).sumOf { (view[i / 3 * 3 + it] * frame[it * 3 + i % 3]).toDouble() }.toFloat() }
    }

    fun reset(now: Long) {
        if (busy) return
        finishTween(now)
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
        finishTween(lastFrame)
        if (guide) endLesson() else {
            if (cube.isSolved()) return
            val found = solve(cube)
            solution = found
            plan = found.lessons.flatMap { it.turns }
            planned = 0
            guide = true
            if (phase == Phase.READY || phase == Phase.SOLVING) assisted = true
            recentre(lastFrame)
        }
        onChange()
    }

    private fun endLesson() {
        guide = false
        solution = null
        plan = emptyList()
        planned = 0
        mistakes = emptyList()
    }

    /** Makes the next turn of the lesson for the learner. */
    fun showMe(now: Long) {
        if (turning != null) return
        val turn = hint ?: return
        if (phase == Phase.READY) {
            phase = Phase.SOLVING
            startedAt = now
        }
        if (phase == Phase.SOLVING) moves++
        undoStack = (undoStack + turn).takeLast(400)
        onTurn()
        animate(turn, 0f, turn.dir * QUARTER, now, 260) { finish(turn, it) }
        onChange()
    }

    /** Keeps the lesson in step with a turn that was just made. */
    private fun follow(turn: Turn) {
        val expected = plan.getOrNull(planned)
        when {
            turn == mistakes.lastOrNull()?.inverse -> mistakes = mistakes.dropLast(1)
            mistakes.isNotEmpty() -> mistakes = mistakes + turn
            turn == expected -> planned++
            // A half turn may be started in either direction.
            expected != null && turn == expected.inverse && plan.getOrNull(planned + 1) == expected -> {
                plan = plan.toMutableList().also { it[planned + 1] = turn }
                planned++
            }
            planned > 0 && turn == plan[planned - 1].inverse -> planned--
            else -> mistakes = mistakes + turn
        }
    }

    private fun clearAttempt() {
        phase = Phase.IDLE
        history = emptyList()
        undoStack = emptyList()
        moves = 0
        finalMs = 0L
        assisted = false
        ranked = true
        celebration = -1f
        endLesson()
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
                cube = CubeState(SIZE)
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
        if (guide) follow(turn)
        if (solved) endLesson()
        if (solved && phase == Phase.SOLVING) {
            phase = Phase.SOLVED
            finalMs = now - startedAt
            undoStack = emptyList()
            if (!assisted && ranked) best = minOf(best ?: finalMs, finalMs)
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
    // One finger can hold or turn the view while another turns a layer.
    private var orbitFinger: Long? = null
    private var layerFinger: Long? = null
    private val orbiting get() = orbitFinger != null
    private var orbitMovedAt = 0L
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f

    /** Where a touch at [x], [y] meets the cube, if it does. */
    private fun pick(x: Float, y: Float): Hit? {
        val camera = camera()
        // The screen point on the plane through the cube's centre, then a ray from the eye to it.
        val origin = camera.project(floatArrayOf(0f, 0f, 0f))
        val scale = camera.scale
        val eye = camera.eye
        val target = timesTransposed(rotation, floatArrayOf((x - origin[0]) / scale, (origin[1] - y) / scale, 0f))
        val ray = FloatArray(3) { target[it] - eye[it] }
        val half = SIZE / 2f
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

    fun down(finger: Long, x: Float, y: Float, now: Long) {
        lastTouch = now
        recentre = null
        velocityX = 0f
        velocityY = 0f
        // A quick next turn lands the one still snapping, or ends the celebration.
        if (layerFinger == null && (turning != null || celebration >= 0f) && !busy) finishTween(now)
        val found = if (busy) null else pick(x, y)
        if (found != null && layerFinger == null) {
            layerFinger = finger
            hit = found
            drag = null
            downX = x
            downY = y
        } else if (found == null && orbitFinger == null) {
            orbitFinger = finger
            lastX = x
            lastY = y
            orbitMovedAt = now
        }
    }

    fun move(finger: Long, x: Float, y: Float, now: Long) {
        lastTouch = now
        if (finger == orbitFinger) {
            val dx = x - lastX
            val dy = y - lastY
            if (dx == 0f && dy == 0f) return
            lastX = x
            lastY = y
            orbitMovedAt = now
            val k = 4.2f / minOf(width, height).coerceAtLeast(1f)
            orbit(dx * k, dy * k)
            velocityX = velocityX * 0.5f + dx * k * 30f
            velocityY = velocityY * 0.5f + dy * k * 30f
            return
        }
        if (finger != layerFinger || busy) return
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
        val layer = (start.point[axis] + SIZE / 2f).toInt().coerceIn(0, SIZE - 1)
        val radial = start.point.copyOf().also { it[axis] = 0f }
        val radius = sqrt(radial.sumOf { (it * it).toDouble() }.toFloat()).coerceAtLeast(0.9f)
        return Drag(
            Turn(axis, layer, 1), downX, downY, screenX / pixelsPerUnit, screenY / pixelsPerUnit,
            pixelsPerUnit * radius, sense,
        )
    }

    fun up(finger: Long, now: Long) {
        lastTouch = now
        if (finger == orbitFinger) {
            orbitFinger = null
            // A finger that was holding still, or let go mid-turn, leaves no spin behind.
            if (now - orbitMovedAt > 80 || layerFinger != null) {
                velocityX = 0f
                velocityY = 0f
            }
            return
        }
        if (finger != layerFinger) return
        layerFinger = null
        val current = drag
        drag = null
        hit = null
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

    /** True when nothing is moving, so there is no need to ask for screen frames. */
    fun resting(now: Long): Boolean {
        if (tween != null || recentre != null || celebration >= 0f || burst >= 0f || hint != null) return false
        if (hit != null || orbiting) return true // the touch handler redraws
        if (abs(velocityX) + abs(velocityY) > 0.05f) return false
        // The slow idle spin.
        return !((phase == Phase.IDLE || phase == Phase.SOLVED) && now - lastTouch > 4000)
    }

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
        recentre?.let { (from, start) ->
            val k = ((now - start) / 350f).coerceIn(0f, 1f)
            rotation = blend(from, home(), easeInOut(k))
            if (k >= 1f) recentre = null
            changed = true
        }

        if (hit == null && !orbiting && recentre == null) {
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
        put("size", "$SIZE")
        put("history", encodeTurns(history))
        // A scramble cut short is saved as plain play.
        val saved = if (phase == Phase.SCRAMBLING) Phase.IDLE else phase
        put("attempt", "${saved.name};$startedAt;$moves;$assisted;$guide;$finalMs;$ranked")
        put("kind", kind.name)
        put("pattern", pattern.name)
        put("stage", stage.name)
        put("best$SIZE", best?.toString().orEmpty())
    }

    fun restore(values: (String) -> String?) {
        kind = ScrambleKind.entries.firstOrNull { it.name == values("kind") } ?: ScrambleKind.FULL
        pattern = CubePattern.entries.firstOrNull { it.name == values("pattern") } ?: CubePattern.CHECKERBOARD
        stage = Stage.entries.firstOrNull { it.name == values("stage") } ?: Stage.CROSS
        best = values("best$SIZE")?.toLongOrNull()
        // A larger cube saved by an earlier version is left behind.
        if ((values("size")?.toIntOrNull() ?: SIZE) != SIZE) return
        history = decodeTurns(values("history").orEmpty(), SIZE)
        history.forEach(cube::apply)
        val parts = values("attempt").orEmpty().split(";")
        if (parts.size >= 6) {
            phase = Phase.entries.firstOrNull { it.name == parts[0] } ?: Phase.IDLE
            startedAt = parts[1].toLongOrNull() ?: 0L
            moves = parts[2].toIntOrNull() ?: 0
            assisted = parts[3].toBoolean()
            finalMs = parts[5].toLongOrNull() ?: 0L
            ranked = parts.getOrNull(6)?.toBoolean() ?: true
        }
    }
}
