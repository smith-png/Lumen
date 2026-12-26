package com.example.games

import kotlin.math.abs

/** The seven beginner stages. Words assume yellow on top and white underneath. */
internal enum class Stage(val title: String, val why: String) {
    CROSS("White cross", "Put each white edge underneath, matching its side centre. The cross is the frame for everything else."),
    CORNERS("White corners", "Drop each white corner into its slot. This finishes the first layer."),
    MIDDLE("Middle layer", "Slide the four edges without yellow into place, leaving the white layer intact."),
    YELLOW_CROSS("Yellow cross", "Flip the top edges so yellow faces up. Their sides are fixed next."),
    YELLOW_EDGES("Match the edges", "Cycle the top edges until each agrees with its side centre."),
    PLACE_CORNERS("Place the corners", "Move each top corner between its own three colours. Twisting comes last."),
    TWIST_CORNERS("Twist the corners", "Turn each corner yellow side up. The lower layers look broken until the end, so keep going."),
}

/** One goal: the pieces it is about (as sets of colours) and the turns that reach it, on the real cube. */
internal class Lesson(val stage: Stage, val pieces: List<Set<Int>>, val turns: List<Turn>, val text: List<String>)

/** [frame] rotates the real cube into the teaching position, as a row-major matrix. */
internal class Solution(val lessons: List<Lesson>, val frame: FloatArray)

private val solved = CubeState(3)
private val spots: List<Pair<IntArray, IntArray>> = solved.stickers.map { it.p.copyOf() to it.n.copyOf() }
private val spotIndex = spots.indices.associateBy { (spots[it].first + spots[it].second).joinToString() }
private val faceOf = IntArray(54) { solved.stickers[it].color }

/** Where each facelet goes under [turn]. */
private fun permutation(turn: Turn): IntArray {
    val cube = CubeState(3)
    cube.apply(turn)
    val to = IntArray(54) { spotIndex.getValue((cube.stickers[it].p + cube.stickers[it].n).joinToString()) }
    return IntArray(54).also { from -> to.forEachIndexed { old, new -> from[new] = old } }
}

private val turnCache = HashMap<Turn, IntArray>()
private fun perm(turn: Turn) = turnCache.getOrPut(turn) { permutation(turn) }

private class Macro(val text: String, val turns: List<Turn>, val isTop: Boolean) {
    val perm = turns.fold(IntArray(54) { it }) { acc, t -> val p = perm(t); IntArray(54) { acc[p[it]] } }
}

private fun macro(text: String) = Macro(text, parseMoves(text), text.all { it in "U'2" })

/** The same algorithm with a different face in front. */
private fun around(text: String, times: Int): String {
    var out = text
    repeat(times) { out = out.map { c -> mapOf('F' to 'R', 'R' to 'B', 'B' to 'L', 'L' to 'F')[c] ?: c }.joinToString("") }
    return out
}

private fun allSides(vararg algorithms: String) = algorithms.flatMap { a -> (0..3).map { macro(around(a, it)) } }

private val tops = listOf("U", "U'", "U2").map(::macro)
private val crossMoves by lazy { "UDRLFB".flatMap { f -> listOf("$f", "$f'", "${f}2") }.map(::macro) }
private val cornerMoves by lazy { tops + allSides("R U R'", "R U' R'", "R U2 R'", "F' U F", "F' U' F", "F' U2 F") }
private val middleMoves by lazy { tops + allSides("U R U' R' U' F' U F", "U' L' U L U F U' F'") }
private val crossAlgs by lazy { tops + allSides("F R U R' U' F'") }
private val edgeAlgs by lazy { tops + allSides("R U R' U R U2 R'") }
private val cornerAlgs by lazy { allSides("U R U' L' U R' U' L", "L' U R U' L U R' U'") }

/** Shortest run of macros, up to [limit], that reaches [goal]. */
private fun search(start: IntArray, moves: List<Macro>, limit: Int, goal: (IntArray) -> Boolean): List<Macro>? {
    val states = Array(limit + 1) { IntArray(54) }
    start.copyInto(states[0])
    val path = arrayOfNulls<Macro>(limit)
    fun dig(depth: Int, max: Int): Boolean {
        if (depth == max) return goal(states[depth])
        val last = path.getOrNull(depth - 1)
        for (m in moves) {
            if (last != null) {
                if (m.isTop && last.isTop) continue
                // Two turns of one face in a row are always one turn.
                if (m.turns[0].axis == last.turns[0].axis && m.turns[0].layer == last.turns[0].layer &&
                    m.text.length <= 2 && last.text.length <= 2
                ) continue
            }
            val from = states[depth]
            val to = states[depth + 1]
            for (i in 0 until 54) to[i] = from[m.perm[i]]
            path[depth] = m
            if (dig(depth + 1, max)) return true
        }
        return false
    }
    for (max in 0..limit) if (dig(0, max)) return path.take(max).map { it!! }
    return null
}

private fun dot(a: IntArray, b: IntArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]

/** A rotation that puts the white centre underneath. */
private fun teachingFrame(cube: CubeState): Array<IntArray> {
    val white = cube.stickers.first { it.color == 0 && it.p.count { v -> v == 0 } == 2 }.n
    val units = (0..2).flatMap { a -> listOf(-1, 1).map { s -> IntArray(3).also { it[a] = s } } }
    val up = IntArray(3) { -white[it] }
    val front = units.first { dot(it, up) == 0 }
    val right = intArrayOf(
        up[1] * front[2] - up[2] * front[1], up[2] * front[0] - up[0] * front[2], up[0] * front[1] - up[1] * front[0],
    )
    return arrayOf(right, up, front)
}

/** Works out the lessons from the cube as it stands, middle slice turns included. */
internal fun solve(cube: CubeState): Solution {
    val q = teachingFrame(cube)
    fun rotated(v: IntArray) = IntArray(3) { dot(q[it], v) }
    val centres = cube.stickers.filter { s -> s.p.count { it == 0 } == 2 }
    // For each colour, the face its centre is on in the teaching position.
    val faceFor = IntArray(6)
    centres.forEach { s -> val n = rotated(s.n); faceFor[s.color] = faceOf[spotIndex.getValue((IntArray(3) { n[it] * 2 } + n).joinToString())] }
    val colourOf = IntArray(6).also { out -> faceFor.forEachIndexed { colour, face -> out[face] = colour } }
    var state = IntArray(54)
    cube.stickers.forEach { state[spotIndex.getValue((rotated(it.p) + rotated(it.n)).joinToString())] = faceFor[it.color] }

    /** The same turn on the real cube. */
    fun real(turn: Turn): Turn {
        val axis = (0..2).first { q[turn.axis][it] != 0 }
        val sign = q[turn.axis][axis]
        return Turn(axis, (sign * (turn.layer * 2 - 2) + 2) / 2, turn.dir * sign)
    }

    val lessons = mutableListOf<Lesson>()
    val pieces = (0 until 54).groupBy { spots[it].first.joinToString() }.values.filter { it.size > 1 }
    fun y(piece: List<Int>) = spots[piece[0]].first[1]
    fun colours(piece: List<Int>) = piece.map { colourOf[faceOf[it]] }.toSet()
    fun home(s: IntArray, piece: List<Int>) = piece.all { s[it] == faceOf[it] }
    fun add(stage: Stage, about: List<List<Int>>, macros: List<Macro>) {
        macros.forEach { m -> state = IntArray(54) { state[m.perm[it]] } }
        val turns = macros.flatMap { it.turns }.map(::real)
        if (turns.isNotEmpty()) lessons += Lesson(stage, about.map(::colours), turns, macros.map { it.text })
    }

    val kept = mutableListOf<List<Int>>()
    fun onePieceAtATime(stage: Stage, targets: List<List<Int>>, moves: List<Macro>, limit: Int) {
        targets.forEach { piece ->
            val path = search(state, moves, limit) { s -> home(s, piece) && kept.all { home(s, it) } }
            add(stage, listOf(piece), checkNotNull(path) { "No way to finish ${stage.title}" })
            kept += piece
        }
    }
    onePieceAtATime(Stage.CROSS, pieces.filter { y(it) == -2 && it.size == 2 }, crossMoves, 8)
    onePieceAtATime(Stage.CORNERS, pieces.filter { y(it) == -2 && it.size == 3 }, cornerMoves, 6)
    onePieceAtATime(Stage.MIDDLE, pieces.filter { y(it) == 0 }, middleMoves, 6)

    val topEdges = pieces.filter { y(it) == 2 && it.size == 2 }
    val topCorners = pieces.filter { y(it) == 2 && it.size == 3 }
    fun whole(stage: Stage, about: List<List<Int>>, moves: List<Macro>, limit: Int, goal: (IntArray) -> Boolean) {
        val path = search(state, moves, limit) { s -> kept.all { home(s, it) } && goal(s) }
        add(stage, about, checkNotNull(path) { "No way to finish ${stage.title}" })
    }
    val up = faceOf[topEdges[0].first { spots[it].second[1] == 1 }]
    whole(Stage.YELLOW_CROSS, topEdges, crossAlgs, 7) { s -> topEdges.all { p -> s[p.first { spots[it].second[1] == 1 }] == up } }
    whole(Stage.YELLOW_EDGES, topEdges, edgeAlgs, 9) { s -> topEdges.all { home(s, it) } }
    kept += topEdges
    whole(Stage.PLACE_CORNERS, topCorners, cornerAlgs, 4) { s ->
        topCorners.all { p -> p.map { s[it] }.toSet() == p.map { faceOf[it] }.toSet() }
    }

    // Twist whatever sits at the front right corner, then bring the next one there with the top layer.
    val corner = topCorners.first { spots[it[0]].first.let { p -> p[0] == 2 && p[2] == 2 } }
    val cornerUp = corner.first { spots[it].second[1] == 1 }
    val twist = macro("R' D' R D R' D' R D")
    val twisting = mutableListOf<Macro>()
    var now = state.copyOf()
    fun play(m: Macro) { twisting += m; now = IntArray(54) { now[m.perm[it]] } }
    repeat(4) {
        var tries = 0
        while (now[cornerUp] != up && tries++ < 2) play(twist)
        play(tops[0])
    }
    while (!(0 until 54).all { now[it] == faceOf[it] }) play(tops[0])
    // Neighbouring top turns read better as one.
    var turns = twisting.flatMap { it.turns }
    var text = twisting.map { it.text }
    if (twisting.all { it.isTop }) { turns = turns.fold(emptyList(), ::pushTurn); text = listOf("U") }
    if (turns.isNotEmpty()) lessons += Lesson(Stage.TWIST_CORNERS, topCorners.map(::colours), turns.map(::real), text)

    val frame = FloatArray(9) { q[it / 3][it % 3].toFloat() }
    return Solution(lessons, frame)
}
