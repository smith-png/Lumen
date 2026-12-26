package com.example.ui.player

import com.example.ui.components.friendlyTitle
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import com.example.R
import com.example.model.MediaItem
import com.example.ui.icons.Ph
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Live picture for a mini player. A TextureView, so it clips and moves like any other view. */
@OptIn(UnstableApi::class)
@Composable
fun MiniVideo(player: Player?, modifier: Modifier = Modifier) {
    Box(modifier = modifier.background(Color.Black)) {
        if (player != null) {
            ContentFrame(
                player = player,
                surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Floating video card for wide screens. Drag it to any corner, or push it off a side to close.
 * Call it with a null item while hidden so it remembers its corner.
 */
@Composable
fun FloatingMiniPlayer(
    item: MediaItem?,
    player: Player?,
    isPlaying: Boolean,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var atStart by rememberSaveable { mutableStateOf(false) }
    var atTop by rememberSaveable { mutableStateOf(false) }
    if (item == null) return
    val close by rememberUpdatedState(onClose)
    val scope = rememberCoroutineScope()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.systemBars),
    ) {
        val cardWidth = min(340.dp, maxWidth * 0.45f)
        val barHeight = 56.dp
        val cardHeight = cardWidth * 9f / 16f + barHeight
        val density = LocalDensity.current
        val minX: Float
        val maxX: Float
        val minY: Float
        val maxY: Float
        val width: Float
        with(density) {
            width = cardWidth.toPx()
            // Clear of the navigation rail on the left.
            minX = 92.dp.toPx()
            maxX = (maxWidth - cardWidth - 20.dp).toPx()
            minY = 16.dp.toPx()
            maxY = (maxHeight - cardHeight - 20.dp).toPx()
        }
        fun corner() = Offset(if (atStart) minX else maxX, if (atTop) minY else maxY)

        val position = remember { Animatable(corner(), Offset.VectorConverter) }
        LaunchedEffect(minX, maxX, minY, maxY) { position.snapTo(corner()) }

        Surface(
            modifier = Modifier
                .offset { IntOffset(position.value.x.roundToInt(), position.value.y.roundToInt()) }
                .width(cardWidth)
                .pointerInput(minX, maxX, minY, maxY) {
                    var dragged = Offset.Zero
                    fun settle() {
                        val x = dragged.x
                        if (x < minX - width * 0.35f || x > maxX + width * 0.35f) {
                            close()
                        } else {
                            atStart = x < (minX + maxX) / 2f
                            atTop = dragged.y < (minY + maxY) / 2f
                            scope.launch { position.animateTo(corner()) }
                        }
                    }
                    detectDragGestures(
                        onDragStart = { dragged = position.value },
                        onDragEnd = { settle() },
                        onDragCancel = { settle() },
                    ) { change, amount ->
                        change.consume()
                        dragged += amount
                        val target = dragged
                        scope.launch { position.snapTo(target) }
                    }
                }
                .clickable(onClick = onExpand)
                .testTag("floating_mini_player"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 12.dp,
        ) {
            Column {
                MiniVideo(player, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                Row(
                    modifier = Modifier.height(barHeight).padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = friendlyTitle(item.title),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onTogglePlayPause) {
                        Icon(
                            imageVector = if (isPlaying) Ph.PauseFill else Ph.PlayFill,
                            contentDescription = stringResource(
                                if (isPlaying) R.string.player_cd_pause else R.string.player_cd_play,
                            ),
                        )
                    }
                    IconButton(onClick = onClose) {
                        Icon(Ph.X, contentDescription = stringResource(R.string.mini_player_cd_stop))
                    }
                }
            }
        }
    }
}
