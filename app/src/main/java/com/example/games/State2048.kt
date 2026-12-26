package com.example.games

import android.content.Context
import androidx.compose.runtime.*

private const val UNDO_LIMIT = 30

/** The saved 2048 game. */
internal class State2048(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("lumen_games", Context.MODE_PRIVATE)

    var board by mutableStateOf(prefs.getString("2048_board", null)?.let(::decode) ?: newBoard())
        private set
    var best by mutableIntStateOf(prefs.getInt("2048_best", 0))
        private set
    var keepGoing by mutableStateOf(prefs.getBoolean("2048_keep", false))
        private set
    private var history by mutableStateOf(
        prefs.getString("2048_history", "").orEmpty().split("#").mapNotNull(::decode),
    )

    var ghosts by mutableStateOf(emptyList<Tile>())
        private set
    var merged by mutableStateOf(emptySet<Int>())
        private set
    var spawned by mutableStateOf(emptySet<Int>())
        private set
    var gained by mutableIntStateOf(0)
        private set
    /** Counts moves, so the same gain twice in a row still animates. */
    var moves by mutableIntStateOf(0)
        private set

    val canUndo get() = history.isNotEmpty()
    val won get() = !keepGoing && hasWon(board)
    val over get() = !won && !canMove(board)

    /** False when nothing could move that way. */
    fun move(dir: Dir): Boolean {
        if (won) return false
        val result = slide(board, dir) ?: return false
        val next = spawn(result.board)
        history = (history + board).takeLast(UNDO_LIMIT)
        gained = next.score - board.score
        ghosts = result.ghosts
        merged = result.merged
        spawned = setOf(result.board.nextId)
        board = next
        best = maxOf(best, next.score)
        moves++
        save()
        return true
    }

    fun undo() {
        val previous = history.lastOrNull() ?: return
        history = history.dropLast(1)
        clearEffects()
        // Ids keep counting up, so a later tile never reuses one that is still on screen.
        board = previous.copy(nextId = board.nextId)
        save()
    }

    fun restart() {
        history = emptyList()
        keepGoing = false
        clearEffects()
        val fresh = newBoard()
        // Fresh ids make the old tiles leave and the new ones grow in.
        val offset = board.nextId
        board = Board(fresh.tiles.map { it.copy(id = it.id + offset) }, 0, fresh.nextId + offset)
        spawned = board.tiles.map { it.id }.toSet()
        save()
    }

    fun continuePlaying() {
        keepGoing = true
        save()
    }

    private fun clearEffects() {
        ghosts = emptyList()
        merged = emptySet()
        spawned = emptySet()
        gained = 0
    }

    private fun save() {
        prefs.edit()
            .putString("2048_board", encode(board))
            .putString("2048_history", history.joinToString("#", transform = ::encode))
            .putInt("2048_best", best)
            .putBoolean("2048_keep", keepGoing)
            .apply()
    }
}
