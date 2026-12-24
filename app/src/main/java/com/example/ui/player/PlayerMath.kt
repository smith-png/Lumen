package com.example.ui.player

/** Dragging across the whole width of the screen moves this far. */
const val SWIPE_SEEK_SPAN_MS = 120_000L
const val MAX_ZOOM = 4f

fun swipeSeekTarget(startMs: Long, dragPx: Float, widthPx: Int, durationMs: Long): Long {
    if (widthPx <= 0) return startMs
    val target = startMs + (dragPx / widthPx * SWIPE_SEEK_SPAN_MS).toLong()
    val end = if (durationMs > 0L) durationMs else Long.MAX_VALUE
    return target.coerceIn(0L, end)
}

fun nextZoom(current: Float, change: Float): Float = (current * change).coerceIn(1f, MAX_ZOOM)

/** How far a zoomed picture may move from the centre before its edge would show. */
fun clampPan(pan: Float, sizePx: Int, zoom: Float): Float {
    val limit = (sizePx * (zoom - 1f) / 2f).coerceAtLeast(0f)
    return pan.coerceIn(-limit, limit)
}
