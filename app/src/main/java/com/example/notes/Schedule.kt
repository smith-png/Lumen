package com.example.notes

const val AGAIN = 0
const val GOOD = 1
const val EASY = 2

/** Spaced repetition: the days until a card comes back, given the last gap and the answer. */
fun nextGap(gap: Int, answer: Int): Int = when (answer) {
  AGAIN -> 0
  GOOD -> if (gap == 0) 1 else maxOf(gap + 1, (gap * 5 + 1) / 2)
  else -> maxOf(4, gap * 7 / 2)
}.coerceAtMost(365)
