package com.example.ui.screens

import com.example.ui.components.friendlyTitle
import com.example.ui.components.LibraryLayout
import com.example.model.MediaItem
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AudioItem
import com.example.model.VideoItem
import com.example.ui.components.ItemActions
import com.example.ui.components.LumenMotion
import com.example.ui.components.MediaSharedElementKey
import com.example.ui.components.MediaThumbnail
import com.example.ui.components.WatchBar
import com.example.ui.components.lumenGlass
import com.example.ui.components.lumenPressScale
import com.example.ui.components.lumenSharedThumbnailBounds
import com.example.ui.components.rememberLumenHaptics
import com.example.ui.components.rowDivider
import com.example.ui.components.selectionMark
import com.example.ui.icons.Ph
import com.example.ui.theme.LumenCharcoal
import com.example.ui.theme.LumenCream

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun VideoMediaCard(
    video: VideoItem,
    sharedSource: String,
    onClick: () -> Unit,
) {
    val haptics = rememberLumenHaptics()
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .lumenPressScale(interactionSource)
            // Small bottom corners, so they don't cut into the file name and details.
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 8.dp, bottomEnd = 8.dp))
            .combinedClickable(
                onLongClick = { ItemActions.toggle(video) },
                interactionSource = interactionSource,
                indication = ripple(color = MaterialTheme.colorScheme.primary),
                onClick = {
                    haptics.click()
                    if (ItemActions.selecting) ItemActions.toggle(video) else onClick()
                },
            )
            .padding(bottom = 4.dp)
            .testTag("video_card_${video.id}"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .lumenSharedThumbnailBounds(
                    MediaSharedElementKey(
                        mediaId = video.id,
                        isVideo = true,
                        source = sharedSource,
                    ),
                )
                .clip(RoundedCornerShape(20.dp))
                .selectionMark(video),
        ) {
            MediaThumbnail(
                item = video,
                shape = RoundedCornerShape(20.dp),
                targetSizePx = 480,
                fallbackIconSize = 34.dp,
                modifier = Modifier.fillMaxSize(),
            )
            WatchBar(video, Modifier.align(Alignment.BottomCenter))

            if (video.formattedResolution.isNotEmpty()) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    shape = RoundedCornerShape(50),
                    color = LumenCharcoal.copy(alpha = 0.88f),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                ) {
                    Text(
                        text = video.formattedResolution,
                        style = MaterialTheme.typography.labelSmall,
                        color = LumenCream,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
                shape = RoundedCornerShape(50),
                color = LumenCharcoal.copy(alpha = 0.90f),
            ) {
                Text(
                    text = video.formattedDuration,
                    style = MaterialTheme.typography.labelMedium,
                    color = LumenCream,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(9.dp))

        Text(
            text = friendlyTitle(video.title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )

        Spacer(modifier = Modifier.height(2.dp))

        Text(
            text = "${video.bucketName} • ${video.formattedSize}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CompactVideoRow(
    video: VideoItem,
    sharedSource: String,
    onClick: () -> Unit,
) {
    val haptics = rememberLumenHaptics()
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (ItemActions.selecting) Modifier else Modifier.rowDivider(126.dp))
            .lumenPressScale(interactionSource, pressedScale = 0.98f)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onLongClick = { ItemActions.toggle(video) },
                interactionSource = interactionSource,
                indication = ripple(color = MaterialTheme.colorScheme.primary),
                onClick = {
                    haptics.click()
                    if (ItemActions.selecting) ItemActions.toggle(video) else onClick()
                },
            )
            .selectionMark(video, 16.dp, row = true)
            .testTag("compact_video_row_${video.id}"),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(104.dp)
                    .height(64.dp)
                    .lumenSharedThumbnailBounds(
                        MediaSharedElementKey(
                            mediaId = video.id,
                            isVideo = true,
                            source = sharedSource,
                        ),
                    ),
            ) {
                MediaThumbnail(
                    item = video,
                    shape = RoundedCornerShape(20.dp),
                    targetSizePx = 280,
                    fallbackIconSize = 24.dp,
                    modifier = Modifier.fillMaxSize(),
                )
                WatchBar(video, Modifier.align(Alignment.BottomCenter), compact = true)
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp),
                    shape = RoundedCornerShape(50),
                    color = LumenCharcoal.copy(alpha = 0.90f),
                ) {
                    Text(
                        text = video.formattedDuration,
                        style = MaterialTheme.typography.labelSmall,
                        color = LumenCream,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = friendlyTitle(video.title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = buildString {
                        if (video.formattedResolution.isNotEmpty()) {
                            append(video.formattedResolution)
                            append(" • ")
                        }
                        append(video.formattedSize)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Icon(
                imageVector = Ph.PlayFill,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .size(22.dp)
                    .alpha(if (ItemActions.selecting) 0f else 1f),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AudioMediaRow(
    track: AudioItem,
    sharedSource: String,
    onClick: () -> Unit,
) {
    val haptics = rememberLumenHaptics()
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (ItemActions.selecting) Modifier else Modifier.rowDivider(82.dp))
            .lumenPressScale(interactionSource, pressedScale = 0.98f)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onLongClick = { ItemActions.toggle(track) },
                interactionSource = interactionSource,
                indication = ripple(color = MaterialTheme.colorScheme.primary),
                onClick = {
                    haptics.click()
                    if (ItemActions.selecting) ItemActions.toggle(track) else onClick()
                },
            )
            .selectionMark(track, 16.dp, row = true)
            .testTag("audio_row_${track.id}"),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MediaThumbnail(
                item = track,
                shape = RoundedCornerShape(20.dp),
                targetSizePx = 220,
                fallbackIconSize = 26.dp,
                modifier = Modifier
                    .size(60.dp)
                    .lumenSharedThumbnailBounds(
                        MediaSharedElementKey(
                            mediaId = track.id,
                            isVideo = false,
                            source = sharedSource,
                        ),
                    ),
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${track.artist} • ${track.album}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.alpha(if (ItemActions.selecting) 0f else 1f),
            ) {
                Text(
                    text = track.formattedDuration,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = track.formattedSize,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** One video or song in whichever layout the page uses. */
@Composable
internal fun MediaTile(item: MediaItem, layout: LibraryLayout, sharedSource: String, onClick: () -> Unit) {
    when (item) {
        is VideoItem ->
            if (layout == LibraryLayout.LIST) CompactVideoRow(item, sharedSource, onClick)
            else VideoMediaCard(item, sharedSource, onClick)
        is AudioItem ->
            if (layout == LibraryLayout.LIST) AudioMediaRow(item, sharedSource, onClick)
            else AudioMediaCard(item, sharedSource, onClick)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AudioMediaCard(track: AudioItem, sharedSource: String, onClick: () -> Unit) {
    val haptics = rememberLumenHaptics()
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .lumenPressScale(interactionSource)
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 8.dp, bottomEnd = 8.dp))
            .combinedClickable(
                onLongClick = { ItemActions.toggle(track) },
                interactionSource = interactionSource,
                indication = ripple(color = MaterialTheme.colorScheme.primary),
                onClick = {
                    haptics.click()
                    if (ItemActions.selecting) ItemActions.toggle(track) else onClick()
                },
            )
            .padding(bottom = 4.dp)
            .testTag("audio_card_${track.id}"),
    ) {
        MediaThumbnail(
            item = track,
            shape = RoundedCornerShape(20.dp),
            targetSizePx = 480,
            fallbackIconSize = 34.dp,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .lumenSharedThumbnailBounds(MediaSharedElementKey(mediaId = track.id, isVideo = false, source = sharedSource))
                .clip(RoundedCornerShape(20.dp))
                .selectionMark(track),
        )
        Spacer(Modifier.height(9.dp))
        Text(
            track.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        Text(
            "${track.artist} • ${track.formattedDuration}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

@Composable
internal fun ScrollToTopFab(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberLumenHaptics()
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(LumenMotion.SnappySpring) + fadeIn(),
        exit = scaleOut(LumenMotion.SnappySpring) + fadeOut(),
        modifier = modifier,
    ) {
        FloatingActionButton(
            onClick = {
                haptics.tick()
                onClick()
            },
            shape = CircleShape,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 0.dp),
            modifier = Modifier
                .clip(CircleShape)
                .lumenGlass()
                .testTag("scroll_to_top_fab"),
        ) {
            Icon(
                imageVector = Ph.CaretUp,
                contentDescription = stringResource(R.string.cd_scroll_top),
            )
        }
    }
}
