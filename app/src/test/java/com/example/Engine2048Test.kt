package com.example

import com.example.games.*
import org.junit.Assert.*
import org.junit.Test

class Engine2048Test {
    /** A board with these values in the top row; 0 is empty. */
    private fun top(vararg values: Int) = Board(
        values.toList().mapIndexedNotNull { c, v -> if (v > 0) Tile(c + 1, v, 0, c) else null },
        nextId = 100,
    )

    private fun row(board: Board) =
        (0..3).map { c -> board.tiles.firstOrNull { it.row == 0 && it.col == c }?.value ?: 0 }

    @Test fun mergesFromTheSideBeingMovedTowards() {
        assertEquals(listOf(4, 2, 0, 0), row(slide(top(2, 2, 2), Dir.LEFT)!!.board))
        assertEquals(listOf(0, 0, 2, 4), row(slide(top(2, 2, 2), Dir.RIGHT)!!.board))
    }

    @Test fun mergesEachTileOnceAndScoresTheSums() {
        val result = slide(top(2, 2, 4, 4), Dir.LEFT)!!.board
        assertEquals(listOf(4, 8, 0, 0), row(result))
        assertEquals(12, result.score)
    }

    @Test fun movesThatChangeNothingAreRefused() {
        assertNull(slide(top(2, 4), Dir.LEFT))
    }

    @Test fun savedBoardsComeBack() {
        val board = newBoard()
        assertEquals(board, decode(encode(board)))
        assertNull(decode(""))
    }
}
