package com.example

import com.example.games.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class CubeTest {
    private fun CubeController.run(from: Long): Long {
        var now = from
        repeat(400) { now += 16; update(now) }
        return now
    }

    @Test fun undoingAScrambleSolvesIt() {
        for (kind in ScrambleKind.entries) for (pattern in CubePattern.entries) {
            val cube = CubeState(3)
            val turns = scrambleFor(kind, pattern, 100L, Random(1))
            turns.forEach(cube::apply)
            assertFalse(cube.isSolved())
            turns.reversed().forEach { cube.apply(it.inverse) }
            assertTrue(cube.isSolved())
        }
    }

    @Test fun theDailyScrambleIsTheSameAllDay() {
        fun daily(day: Long) = scrambleFor(ScrambleKind.DAILY, CubePattern.CHECKERBOARD, day, Random.Default)
        assertEquals(daily(5L), daily(5L))
        assertNotEquals(daily(5L), daily(6L))
    }

    /** The superflip leaves every corner home and flips every edge, which checks the notation. */
    @Test fun movesAreReadAsWritten() {
        val cube = CubeState(3)
        parseMoves(CubePattern.SUPERFLIP.moves).forEach(cube::apply)
        for (sticker in cube.stickers) {
            val solved = CubeState(3).stickers.first { it.p.contentEquals(sticker.p) && it.n.contentEquals(sticker.n) }
            val edge = sticker.p.count { it == 0 } == 1
            assertEquals(!edge, sticker.color == solved.color)
        }
    }

    @Test fun aPlayedScrambleLandsWhereItsTurnsDo() {
        val played = CubeController()
        played.startScramble(1000L, 7L, Random(3))
        played.run(1000L)
        val expected = CubeState(3)
        scrambleFor(ScrambleKind.FULL, CubePattern.CHECKERBOARD, 7L, Random(3)).forEach(expected::apply)
        fun picture(cube: CubeState) =
            cube.stickers.map { "${it.p.joinToString()};${it.n.joinToString()};${it.color}" }.sorted()
        assertEquals(picture(expected), picture(played.cube))
        assertEquals(Phase.READY, played.phase)
    }

    @Test fun savedCubesComeBack() {
        val first = CubeController()
        first.choose(ScrambleKind.EASY)
        first.startScramble(1000L, 1L, Random(2))
        first.run(1000L)
        val saved = first.save()
        val second = CubeController()
        second.restore { saved[it] }
        assertEquals(ScrambleKind.EASY, second.kind)
        assertEquals(Phase.READY, second.phase)
        assertFalse(second.cube.isSolved())
    }

    @Test fun aLargerSavedCubeIsLeftBehind() {
        val saved = mapOf("size" to "4", "history" to "0,0,1", "best3" to "1234")
        val cube = CubeController()
        cube.restore { saved[it] }
        assertTrue(cube.cube.isSolved())
        assertEquals(1234L, cube.best)
    }

    @Test fun theTeacherSolvesAnyCube() {
        val random = Random(11)
        repeat(150) {
            val cube = CubeState(3)
            // Any layer, so that moved centres are covered too.
            repeat(30) { cube.apply(Turn(random.nextInt(3), random.nextInt(3), if (random.nextBoolean()) 1 else -1)) }
            solve(cube).lessons.forEach { lesson -> lesson.turns.forEach(cube::apply) }
            assertTrue(cube.isSolved())
        }
    }

    @Test fun aLessonCanBeFollowedToTheEnd() {
        val cube = CubeController()
        cube.startScramble(1000L, 1L, Random(5))
        var now = cube.run(1000L)
        cube.toggleGuide()
        while (cube.hint != null) {
            cube.showMe(now)
            now = cube.run(now)
        }
        assertTrue(cube.cube.isSolved())
    }
}
