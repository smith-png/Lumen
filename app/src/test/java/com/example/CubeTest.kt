package com.example

import com.example.games.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class CubeTest {
    @Test fun undoingAScrambleSolvesIt() {
        for (n in 3..5) {
            val cube = CubeState(n)
            val turns = scramble(n, Random(n))
            turns.forEach(cube::apply)
            assertFalse(cube.isSolved())
            turns.reversed().forEach { cube.apply(it.inverse) }
            assertTrue(cube.isSolved())
        }
    }

    @Test fun savedCubesComeBack() {
        val first = CubeController(4)
        val saved = first.save()
        val second = CubeController()
        second.restore { saved[it] }
        assertEquals(4, second.size)
    }
}
