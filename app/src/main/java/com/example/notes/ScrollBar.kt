package com.example.notes

/** Where the thumb of a scroll bar sits. All values are screen pixels. */
object ScrollBar {
  /** Thumb start and length, or null when everything already fits. */
  fun thumb(total: Float, view: Float, scroll: Float, shortest: Float): Pair<Float, Float>? {
    if (view <= 0f || total <= view + 1f) return null
    val length = (view * view / total).coerceAtLeast(shortest).coerceAtMost(view)
    return (scroll / (total - view)).coerceIn(0f, 1f) * (view - length) to length
  }

  /** The scroll position that puts the thumb's start at [start]. */
  fun scrollFor(start: Float, length: Float, total: Float, view: Float): Float {
    if (view - length <= 0f) return 0f
    return (start / (view - length)).coerceIn(0f, 1f) * (total - view)
  }
}
