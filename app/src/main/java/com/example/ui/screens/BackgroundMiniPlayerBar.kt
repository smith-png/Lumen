package com.example.ui.screens

import com.example.ui.components.friendlyTitle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.example.R
import com.example.model.AudioItem
import com.example.model.VideoItem
import com.example.ui.components.MediaThumbnail
import com.example.ui.icons.Ph
import com.example.ui.player.MiniVideo
import com.example.viewmodel.PlaybackSession

@Composable
internal fun BackgroundMiniPlayerBar(
    session: PlaybackSession,
    player: Player?,
    isPlaying: Boolean,
    hasNext: Boolean,
    onOpenFullScreen: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onStopAndClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val item = session.currentItem
    val subtitleText = when (item) {
        is AudioItem -> "${item.artist} • ${item.album}"
        is VideoItem -> item.bucketName
    }

    // A sideways swipe closes a video bar.
    var swipeX by remember { mutableStateOf(0f) }
    val close by rememberUpdatedState(onStopAndClose)
    val swipe = if (item is VideoItem) {
        Modifier
            .graphicsLayer {
                translationX = swipeX
                alpha = 1f - (kotlin.math.abs(swipeX) / size.width).coerceIn(0f, 0.8f)
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { if (kotlin.math.abs(swipeX) > size.width * 0.3f) close() else swipeX = 0f },
                    onDragCancel = { swipeX = 0f },
                ) { change, amount ->
                    change.consume()
                    swipeX += amount
                }
            }
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .then(swipe)
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onOpenFullScreen)
            .testTag("background_mini_player"),
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (item is VideoItem) {
                MiniVideo(player, Modifier.size(width = 96.dp, height = 54.dp).clip(RoundedCornerShape(16.dp)))
            } else {
                MediaThumbnail(
                    item = item,
                    shape = CircleShape,
                    targetSizePx = 160,
                    fallbackIconSize = 22.dp,
                    modifier = Modifier.size(46.dp),
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = friendlyTitle(item.title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitleText.isNotBlank()) {
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier.testTag("mini_player_play_pause_button"),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Ph.PauseFill else Ph.PlayFill,
                            contentDescription = stringResource(
                                if (isPlaying) R.string.player_cd_pause else R.string.player_cd_play,
                            ),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            if (hasNext) {
                IconButton(
                    onClick = onNext,
                    modifier = Modifier.testTag("mini_player_next_button"),
                ) {
                    Icon(
                        imageVector = Ph.SkipForwardFill,
                        contentDescription = stringResource(R.string.player_cd_next),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            IconButton(
                onClick = onStopAndClose,
                modifier = Modifier.testTag("mini_player_stop_button"),
            ) {
                Icon(
                    imageVector = Ph.X,
                    contentDescription = stringResource(R.string.mini_player_cd_stop),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
