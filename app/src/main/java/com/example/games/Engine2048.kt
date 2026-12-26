package com.example.games

import kotlin.random.Random

internal const val SIZE_2048 = 4
internal const val GOAL_2048 = 2048

internal enum class Dir { LEFT, RIGHT, UP, DOWN }

internal data class Tile(val id: Int, val value: Int, val row: Int, val col: Int)

internal data class Board(val tiles: List<Tile>, val score: Int = 0, val nextId: Int = 1)

/** [ghosts] are the tiles that merged away, at their destination, so they can slide there. */
internal data class MoveResult(
    val board: Board,
    val ghosts: List<Tile>,
    val merged: Set<Int>,
)

/** Adds a 2 (90%) or a 4 (10%) on a random empty cell. */
internal fun spawn(board: Board, random: Random = Random.Default): Board {
    val taken = board.tiles.map { it.row * SIZE_2048 + it.col }.toSet()
    val empty = (0 until SIZE_2048 * SIZE_2048).filter { it !in taken }
    if (empty.isEmpty()) return board
    val cell = empty[random.nextInt(empty.size)]
    val value = if (random.nextFloat() < 0.9f) 2 else 4
    val tile = Tile(board.nextId, value, cell / SIZE_2048, cell % SIZE_2048)
    return Board(board.tiles + tile, board.score, board.nextId + 1)
}

internal fun newBoard(random: Random = Random.Default) = spawn(spawn(Board(emptyList()), random), random)

/** Null when the move changes nothing. Does not add the new tile. */
internal fun slide(board: Board, dir: Dir): MoveResult? {
    val horizontal = dir == Dir.LEFT || dir == Dir.RIGHT
    val reverse = dir == Dir.RIGHT || dir == Dir.DOWN
    val tiles = mutableListOf<Tile>()
    val ghosts = mutableListOf<Tile>()
    val merged = mutableSetOf<Int>()
    var score = board.score
    var nextId = board.nextId
    var moved = false

    for (line in 0 until SIZE_2048) {
        val row = board.tiles.filter { (if (horizontal) it.row else it.col) == line }
            .sortedBy { (if (horizontal) it.col else it.row) * (if (reverse) -1 else 1) }
        var index = 0
        var slot = 0
        while (index < row.size) {
            val position = if (reverse) SIZE_2048 - 1 - slot else slot
            val r = if (horizontal) line else position
            val c = if (horizontal) position else line
            val first = row[index]
            val second = row.getOrNull(index + 1)
            if (second != null && second.value == first.value) {
                tiles += Tile(nextId, first.value * 2, r, c)
                merged += nextId++
                ghosts += first.copy(row = r, col = c)
                ghosts += second.copy(row = r, col = c)
                score += first.value * 2
                moved = true
                index += 2
            } else {
                if (first.row != r || first.col != c) moved = true
                tiles += first.copy(row = r, col = c)
                index++
            }
            slot++
        }
    }
    return if (moved) MoveResult(Board(tiles, score, nextId), ghosts, merged) else null
}

internal fun canMove(board: Board) = Dir.entries.any { slide(board, it) != null }

internal fun hasWon(board: Board) = board.tiles.any { it.value >= GOAL_2048 }

internal fun encode(board: Board): String =
    "${board.score};${board.nextId};" + board.tiles.joinToString("|") { "${it.id},${it.value},${it.row},${it.col}" }

/** Null for anything that is not a saved board. */
internal fun decode(text: String): Board? = runCatching {
    val (score, nextId, list) = text.split(";")
    val tiles = list.split("|").map { item ->
        val (id, value, row, col) = item.split(",").map { it.toInt() }
        require(row in 0 until SIZE_2048 && col in 0 until SIZE_2048)
        Tile(id, value, row, col)
    }
    Board(tiles, score.toInt(), nextId.toInt())
}.getOrNull()
