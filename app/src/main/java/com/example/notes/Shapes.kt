package com.example.notes

import kotlin.math.hypot

/** Plain geometry for the lasso and line snapping. Points are x, y pairs. */
object Shapes {
  /** True when the point is inside the closed loop. */
  fun inside(x: Float, y: Float, loop: List<Float>): Boolean {
    var result = false
    var j = loop.size - 2
    for (i in 0 until loop.size - 1 step 2) {
      val xi = loop[i]
      val yi = loop[i + 1]
      val xj = loop[j]
      val yj = loop[j + 1]
      if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) result = !result
      j = i
    }
    return result
  }

  /** True when every point stays close to the line from the first to the last. */
  fun straight(points: List<Float>): Boolean {
    if (points.size < 4) return false
    val x = points[0]
    val y = points[1]
    val dx = points[points.size - 2] - x
    val dy = points[points.size - 1] - y
    val length = hypot(dx, dy)
    if (length < 20f) return false
    val limit = maxOf(4f, length * 0.08f)
    return (0 until points.size - 1 step 2).all {
      val px = points[it] - x
      val py = points[it + 1] - y
      val along = (px * dx + py * dy) / length
      kotlin.math.abs(px * dy - py * dx) / length <= limit && along >= -limit && along <= length + limit
    }
  }
}
