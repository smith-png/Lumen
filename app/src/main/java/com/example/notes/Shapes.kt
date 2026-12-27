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

  /**
   * The neat outline for a rough stroke: a line, an upright rectangle or an ellipse,
   * or null when it looks like none of them.
   */
  fun fit(points: List<Float>): List<Float>? {
    if (straight(points)) {
      return along(listOf(points[0], points[1], points[points.size - 2], points[points.size - 1]))
    }
    if (points.size < 16) return null
    val xs = points.filterIndexed { i, _ -> i % 2 == 0 }
    val ys = points.filterIndexed { i, _ -> i % 2 == 1 }
    val left = xs.min()
    val right = xs.max()
    val top = ys.min()
    val bottom = ys.max()
    val halfW = (right - left) / 2
    val halfH = (bottom - top) / 2
    if (halfW < 8f || halfH < 8f) return null
    // Only closed strokes become shapes.
    if (hypot(xs.first() - xs.last(), ys.first() - ys.last()) > maxOf(halfW, halfH) * 0.6f) return null
    val cx = left + halfW
    val cy = top + halfH
    // Average distance of the stroke from each shape, relative to its size.
    var box = 0f
    var oval = 0f
    for (i in xs.indices) {
      val x = kotlin.math.abs(xs[i] - cx) / halfW
      val y = kotlin.math.abs(ys[i] - cy) / halfH
      box += kotlin.math.abs(1f - maxOf(x, y))
      oval += kotlin.math.abs(1f - hypot(x, y))
    }
    if (minOf(box, oval) / xs.size > 0.12f) return null
    if (box < oval) {
      return along(listOf(left, top, right, top, right, bottom, left, bottom, left, top))
    }
    return (0..48).flatMap {
      val angle = it * Math.PI / 24
      listOf(cx + halfW * kotlin.math.cos(angle).toFloat(), cy + halfH * kotlin.math.sin(angle).toFloat())
    }
  }

  /** Extra points on each edge, so smoothing does not round the corners. */
  private fun along(corners: List<Float>): List<Float> {
    val out = mutableListOf(corners[0], corners[1])
    for (i in 2 until corners.size step 2) {
      for (step in 1..20) {
        val t = step / 20f
        out.add(corners[i - 2] + (corners[i] - corners[i - 2]) * t)
        out.add(corners[i - 1] + (corners[i + 1] - corners[i - 1]) * t)
      }
    }
    return out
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
