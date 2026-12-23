package com.example.ui.components

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.example.data.MediaThumbnailRequest
import com.example.model.AudioItem
import com.example.model.MediaItem
import com.example.model.VideoItem

object LumenMotion {
    val StandardSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

    val SnappySpring = spring<Float>(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMedium,
    )

    val SharedBoundsSpring = spring<Rect>(
        dampingRatio = 0.86f,
        stiffness = Spring.StiffnessMediumLow,
    )
}

data class MediaSharedElementKey(
    val mediaId: Long,
    val isVideo: Boolean,
    val source: String,
)

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalAnimatedVisibilityScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

@OptIn(ExperimentalSharedTransitionApi::class)
fun Modifier.lumenSharedThumbnailBounds(
    key: MediaSharedElementKey,
): Modifier = composed {
    val sharedScope = LocalSharedTransitionScope.current
    val visibilityScope = LocalAnimatedVisibilityScope.current
    if (sharedScope != null && visibilityScope != null) {
        with(sharedScope) {
            this@composed.sharedBounds(
                sharedContentState = rememberSharedContentState(key = key),
                animatedVisibilityScope = visibilityScope,
                boundsTransform = { _, _ -> LumenMotion.SharedBoundsSpring },
                resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.Center,
                ),
            )
        }
    } else {
        this
    }
}

class LumenHaptics(
    private val view: View,
    private val haptic: HapticFeedback,
) {
    fun tick() {
        val performed = view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        if (!performed) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun click() {
        val performed = view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        if (!performed) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
}

@Composable
fun rememberLumenHaptics(): LumenHaptics {
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    return remember(view, haptic) { LumenHaptics(view, haptic) }
}

fun Modifier.lumenPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.965f,
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = LumenMotion.SnappySpring,
        label = "lumen_press_scale",
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun MediaThumbnail(
    item: MediaItem,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp),
    targetSizePx: Int = 420,
    fallbackIconSize: Dp = 28.dp,
) {
    val context = LocalContext.current
    var showFallback by remember(item.thumbnailCacheKey) { mutableStateOf(false) }

    val request = remember(item.thumbnailCacheKey, targetSizePx) {
        ImageRequest.Builder(context)
            .data(MediaThumbnailRequest(item = item, targetWidthPx = targetSizePx, targetHeightPx = targetSizePx))
            .size(targetSizePx)
            .precision(Precision.INEXACT)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        if (showFallback) {
            Icon(
                imageVector = when (item) {
                    is VideoItem -> Icons.Rounded.Movie
                    is AudioItem -> Icons.Rounded.MusicNote
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.size(fallbackIconSize),
            )
        } else {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onState = { state ->
                    if (state is AsyncImagePainter.State.Error) {
                        showFallback = true
                    }
                },
            )
        }
    }
}
