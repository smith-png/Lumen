package com.example.games

import kotlin.random.Random

/** The kinds of scramble on offer. Easy and patterns do not set records. */
internal enum class ScrambleKind(val label: String) { FULL("Full"), EASY("Easy"), PATTERN("Patterns"), DAILY("Daily"), PRACTICE("Practice") }

/** Well-known pictures, made from a solved cube. */
internal enum class CubePattern(val label: String, val moves: String) {
    CHECKERBOARD("Checkerboard", "U2 D2 F2 B2 L2 R2"),
    CUBE_IN_CUBE("Cube in cube", "F L F U' R U F2 L2 U' L' B D' B' L2 U"),
    SUPERFLIP("Superflip", "U R2 F B R B2 R U2 L B2 R U' D' R2 F R' L B2 U2 F2"),
}

private const val FACES = "LRDUBF" // pairs share an axis: x, y, z

/** A move on face [face] of [FACES]: [quarters] is 1 clockwise, 2 a half turn, 3 anticlockwise. */
private fun faceTurns(face: Int, quarters: Int): List<Turn> {
    val positive = face % 2 == 1
    val clockwise = if (positive) -1 else 1
    val turn = Turn(face / 2, if (positive) 2 else 0, if (quarters == 3) -clockwise else clockwise)
    return List(if (quarters == 2) 2 else 1) { turn }
}

/** Standard notation such as "R U' F2", as quarter turns. */
internal fun parseMoves(text: String): List<Turn> = text.split(" ").flatMap { move ->
    val quarters = when {
        move.endsWith("2") -> 2
        move.endsWith("'") -> 3
        else -> 1
    }
    faceTurns(FACES.indexOf(move[0]), quarters)
}

/** [count] random face moves. A face never repeats, nor does an axis run three times. */
private fun randomMoves(count: Int, random: Random): List<Turn> {
    val faces = mutableListOf<Int>()
    val out = mutableListOf<Turn>()
    while (faces.size < count) {
        val face = random.nextInt(6)
        val last = faces.lastOrNull()
        if (face == last) continue
        if (last != null && last / 2 == face / 2 && faces.getOrNull(faces.size - 2)?.div(2) == face / 2) continue
        faces += face
        out += faceTurns(face, 1 + random.nextInt(3))
    }
    return out
}

/** The turns for one scramble. [day] fixes the daily one. */
internal fun scrambleFor(kind: ScrambleKind, pattern: CubePattern, day: Long, random: Random, stage: Stage = Stage.CROSS): List<Turn> = when (kind) {
    ScrambleKind.FULL -> randomMoves(20, random)
    ScrambleKind.EASY -> randomMoves(4, random)
    ScrambleKind.PATTERN -> parseMoves(pattern.moves)
    ScrambleKind.DAILY -> randomMoves(20, Random(day))
    ScrambleKind.PRACTICE -> practiceMoves(stage, random)
}

/** A random scramble with every stage before [stage] already done. */
private fun practiceMoves(stage: Stage, random: Random): List<Turn> {
    while (true) {
        val turns = randomMoves(20, random)
        val cube = CubeState(3)
        turns.forEach(cube::apply)
        val lessons = solve(cube).lessons
        // Try again if luck has already done the stage being practised.
        if (lessons.any { it.stage == stage }) {
            return turns + lessons.filter { it.stage < stage }.flatMap { it.turns }
        }
    }
}
