package com.example.ui.player

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import com.example.model.VideoItem
import com.example.ui.components.MediaSharedElementKey

@OptIn(UnstableApi::class)
@Composable
internal fun VideoStageWithAspect(
    player: Player?,
    video: VideoItem,
    aspectMode: VideoAspectMode,
    sharedKey: MediaSharedElementKey,
    zoom: Float,
    panX: Float,
    panY: Float,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        val targetRatio = when (aspectMode) {
            VideoAspectMode.RATIO_16_9 -> 16f / 9f
            VideoAspectMode.RATIO_4_3 -> 4f / 3f
            else -> null
        }

        val frameModifier = if (targetRatio != null && maxWidth > 0.dp && maxHeight > 0.dp) {
            val containerRatio = maxWidth.value / maxHeight.value
            if (containerRatio > targetRatio) {
                Modifier
                    .height(maxHeight)
                    .width(maxHeight * targetRatio)
            } else {
                Modifier
                    .width(maxWidth)
                    .height(maxWidth / targetRatio)
            }
        } else {
            Modifier.fillMaxSize()
        }

        val contentScale = when (aspectMode) {
            VideoAspectMode.FIT -> ContentScale.Fit
            VideoAspectMode.FILL -> ContentScale.Crop
            VideoAspectMode.STRETCH,
            VideoAspectMode.RATIO_16_9,
            VideoAspectMode.RATIO_4_3,
            -> ContentScale.FillBounds
        }

        // Zoom makes the video itself larger; scaling a layer does not work reliably
        // with a video surface.
        val zoomedModifier = if (zoom > 1f) {
            val baseWidth = if (targetRatio == null) {
                maxWidth
            } else {
                minOf(maxWidth, maxHeight * targetRatio)
            }
            val baseHeight = if (targetRatio == null) {
                maxHeight
            } else {
                minOf(maxHeight, maxWidth / targetRatio)
            }
            val density = LocalDensity.current
            Modifier
                .offset(x = with(density) { panX.toDp() }, y = with(density) { panY.toDp() })
                .requiredSize(baseWidth * zoom, baseHeight * zoom)
        } else {
            frameModifier
        }

        Box(
            modifier = zoomedModifier,
            contentAlignment = Alignment.Center,
        ) {
            if (player != null) {
                ContentFrame(
                    player = player,
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize(),
                )
            }

        }
    }
}
