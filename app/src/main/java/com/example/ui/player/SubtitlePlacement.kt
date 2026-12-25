package com.example.ui.player

import android.text.Layout as TextLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.text.Cue
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Where a subtitle asks to be, as fractions of the picture. The anchors say which part of the
 * box sits on that point: 0 is its left or top edge, 0.5 its middle, 1 its right or bottom.
 */
private data class CueSpot(val x: Float, val anchorX: Float, val y: Float, val anchorY: Float)

private fun anchorFraction(anchor: Int, unset: Float): Float = when (anchor) {
    Cue.ANCHOR_TYPE_START -> 0f
    Cue.ANCHOR_TYPE_MIDDLE -> 0.5f
    Cue.ANCHOR_TYPE_END -> 1f
    else -> unset
}

/** Null means an ordinary bottom-centre line, which follows the height chosen in Settings. */
private fun spotOf(cue: Cue): CueSpot? {
    var x = 0.5f
    var anchorX = 0.5f
    if (cue.position != Cue.DIMEN_UNSET) {
        x = cue.position
        anchorX = anchorFraction(cue.positionAnchor, 0.5f)
    } else if (cue.textAlignment == TextLayout.Alignment.ALIGN_NORMAL) {
        x = 0.05f
        anchorX = 0f
    } else if (cue.textAlignment == TextLayout.Alignment.ALIGN_OPPOSITE) {
        x = 0.95f
        anchorX = 1f
    }
    val centred = abs(x - 0.5f) < 0.05f && anchorX == 0.5f

    var y = 0.95f
    var anchorY = 1f
    var atBottom = true
    if (cue.line != Cue.DIMEN_UNSET) {
        if (cue.lineType == Cue.LINE_TYPE_NUMBER) {
            // Counted in text lines: from the top, or from the bottom when negative.
            if (cue.line >= 0f) {
                y = (0.05f + cue.line * 0.0533f).coerceAtMost(0.95f)
                anchorY = 0f
                atBottom = false
            }
        } else {
            y = cue.line
            anchorY = anchorFraction(cue.lineAnchor, 0f)
            atBottom = y >= 0.8f
        }
    }
    return if (atBottom && centred) null else CueSpot(x, anchorX, y, anchorY)
}

/**
 * Draws the active subtitles where the file puts them. [videoAspect] is width over height of the
 * letterboxed picture, or null when the picture fills the screen.
 */
@Composable
fun PositionedSubtitles(
    cues: List<Cue>,
    videoAspect: Float?,
    bottom: Dp,
    controlsShown: Boolean,
    modifier: Modifier = Modifier,
) {
    val groups = cues.groupBy { spotOf(it) }.toList()
    Layout(
        modifier = modifier.fillMaxSize(),
        content = {
            groups.forEach { (spot, grouped) ->
                SubtitleOverlayBox(
                    cues = grouped.map { it.text.toString() },
                    textAlign = when (spot?.anchorX) {
                        0f -> TextAlign.Start
                        1f -> TextAlign.End
                        else -> TextAlign.Center
                    },
                )
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val margin = 24.dp.roundToPx()
        val boxLimit = Constraints(maxWidth = (width - margin * 2).coerceAtLeast(0))
        val placeables = measurables.map { it.measure(boxLimit) }

        var pictureWidth = width.toFloat()
        var pictureHeight = height.toFloat()
        if (videoAspect != null && height > 0) {
            if (width.toFloat() / height > videoAspect) {
                pictureWidth = height * videoAspect
            } else {
                pictureHeight = width / videoAspect
            }
        }
        val left = (width - pictureWidth) / 2f
        val top = (height - pictureHeight) / 2f
        // Stay clear of the player's top and bottom controls while they are showing.
        val minY = (if (controlsShown) 96.dp else 8.dp).roundToPx()
        val floor = (if (controlsShown) 196.dp else 8.dp).roundToPx()

        layout(width, height) {
            // Highest first, so boxes that would overlap are pushed down and not hidden.
            val placed = mutableListOf<IntArray>() // left, top, right, bottom
            groups.indices.sortedBy { groups[it].first?.y ?: 2f }.forEach { i ->
                val box = placeables[i]
                val spot = groups[i].first
                var x: Int
                var y: Int
                if (spot == null) {
                    x = (width - box.width) / 2
                    y = height - bottom.roundToPx() - box.height
                } else {
                    x = (left + spot.x * pictureWidth - box.width * spot.anchorX).roundToInt()
                    y = (top + spot.y * pictureHeight - box.height * spot.anchorY).roundToInt()
                    x = x.coerceIn(0, (width - box.width).coerceAtLeast(0))
                    y = y.coerceIn(minY, (height - floor - box.height).coerceAtLeast(minY))
                    placed.forEach { other ->
                        val overlaps = x < other[2] && x + box.width > other[0] &&
                            y < other[3] && y + box.height > other[1]
                        if (overlaps) y = other[3]
                    }
                }
                placed.add(intArrayOf(x, y, x + box.width, y + box.height))
                box.place(x, y)
            }
        }
    }
}
