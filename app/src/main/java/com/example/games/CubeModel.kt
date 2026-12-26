package com.example.games

import kotlin.random.Random

/** A quarter turn of one layer: [axis] 0..2 is x, y, z and [dir] +1 is right-handed about it. */
internal data class Turn(val axis: Int, val layer: Int, val dir: Int) {
    val inverse get() = copy(dir = -dir)
}

/** One coloured square: the cubie it is on (doubled coordinates) and the way it faces. */
internal class Sticker(var p: IntArray, var n: IntArray, val color: Int)

private fun quarter(v: IntArray, axis: Int, dir: Int): IntArray = when (axis) {
    0 -> intArrayOf(v[0], -dir * v[2], dir * v[1])
    1 -> intArrayOf(dir * v[2], v[1], -dir * v[0])
    else -> intArrayOf(-dir * v[1], dir * v[0], v[2])
}

/** An N by N cube. Colours are U D F B R L = 0..5. */
internal class CubeState(val n: Int) {
    val stickers: List<Sticker> = buildList {
        val normals = listOf(
            intArrayOf(0, 1, 0), intArrayOf(0, -1, 0), intArrayOf(0, 0, 1),
            intArrayOf(0, 0, -1), intArrayOf(1, 0, 0), intArrayOf(-1, 0, 0),
        )
        normals.forEachIndexed { color, normal ->
            val axis = normal.indexOfFirst { it != 0 }
            for (a in 0 until n) for (b in 0 until n) {
                val p = IntArray(3)
                p[axis] = normal[axis] * (n - 1)
                p[(axis + 1) % 3] = 2 * a - (n - 1)
                p[(axis + 2) % 3] = 2 * b - (n - 1)
                add(Sticker(p, normal.copyOf(), color))
            }
        }
    }

    fun layerOf(p: IntArray, axis: Int) = (p[axis] + n - 1) / 2

    fun apply(turn: Turn) {
        stickers.forEach {
            if (layerOf(it.p, turn.axis) == turn.layer) {
                it.p = quarter(it.p, turn.axis, turn.dir)
                it.n = quarter(it.n, turn.axis, turn.dir)
            }
        }
    }

    /** Every face shows a single colour. */
    fun isSolved() = stickers.groupBy { it.n.joinToString() }.values.all { face ->
        face.all { it.color == face[0].color }
    }
}

internal fun scrambleLength(n: Int) = when (n) {
    3 -> 20
    4 -> 40
    else -> 60
}

/** Random turns that never repeat a layer while the axis stays the same. Middle layers are left alone. */
internal fun scramble(n: Int, random: Random = Random.Default): List<Turn> {
    val out = mutableListOf<Turn>()
    var axis = -1
    val used = mutableSetOf<Int>()
    while (out.size < scrambleLength(n)) {
        val turn = Turn(random.nextInt(3), random.nextInt(n), if (random.nextBoolean()) 1 else -1)
        if (n % 2 == 1 && turn.layer == n / 2) continue
        if (turn.axis != axis) {
            axis = turn.axis
            used.clear()
        }
        if (used.add(turn.layer)) out += turn
    }
    return out
}

/** Adds a turn, cancelling it against its opposite among the trailing turns on the same axis. */
internal fun pushTurn(history: List<Turn>, turn: Turn): List<Turn> {
    var i = history.lastIndex
    while (i >= 0 && history[i].axis == turn.axis) {
        if (history[i] == turn.inverse) return history.filterIndexed { index, _ -> index != i }
        i--
    }
    return history + turn
}

/** Standard-looking notation: R, R', 2U, 3F'. */
internal fun notation(n: Int, turn: Turn): String {
    val positive = turn.layer >= n / 2.0
    val depth = if (positive) n - turn.layer else turn.layer + 1
    val letter = listOf("L" to "R", "D" to "U", "B" to "F")[turn.axis]
    val clockwise = turn.dir == if (positive) -1 else 1
    return (if (depth > 1) "$depth" else "") +
        (if (positive) letter.second else letter.first) + (if (clockwise) "" else "'")
}

internal fun encodeTurns(turns: List<Turn>) = turns.joinToString(" ") { "${it.axis},${it.layer},${it.dir}" }

internal fun decodeTurns(text: String, n: Int): List<Turn> = text.split(" ").mapNotNull { item ->
    val v = item.split(",").mapNotNull { it.toIntOrNull() }
    if (v.size == 3 && v[0] in 0..2 && v[1] in 0 until n && (v[2] == 1 || v[2] == -1)) Turn(v[0], v[1], v[2])
    else null
}

/** Average of the last [count] times without the best and the worst. */
internal fun averageOf(times: List<Long>, count: Int): Long? =
    if (times.size < count) null else times.takeLast(count).sorted().drop(1).dropLast(1).average().toLong()
