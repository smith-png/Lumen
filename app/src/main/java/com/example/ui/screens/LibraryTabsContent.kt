package com.example.ui.screens

import androidx.compose.foundation.border
import com.example.ui.components.coverTint
import com.example.ui.components.rowDivider
import androidx.compose.ui.platform.LocalConfiguration
import com.example.ui.components.ItemActions
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.grid.GridItemSpan
import com.example.ui.components.rememberWatchProgress
import com.example.ui.components.continueWatching
import com.example.ui.components.ContinueWatchingRow
import com.example.ui.components.WatchBar
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import com.example.ui.components.splitsColumns
import com.example.ui.components.rememberFold
import com.example.ui.components.LocalBottomBarInset
import com.example.ui.components.lumenGlass
import com.example.ui.components.lumenHazeSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import com.example.ui.icons.Ph
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AudioItem
import com.example.model.LibraryTab
import com.example.model.MediaFolder
import com.example.model.MediaItem
import com.example.model.VideoItem
import com.example.ui.components.LibraryEmptyState
import com.example.ui.components.LumenMotion
import com.example.ui.components.MediaSharedElementKey
import com.example.ui.components.MediaThumbnail
import com.example.ui.components.lumenPressScale
import com.example.ui.components.lumenSharedThumbnailBounds
import com.example.ui.components.rememberLumenHaptics
import com.example.ui.theme.LumenCharcoal
import com.example.ui.theme.LumenCream
import kotlinx.coroutines.launch

@Composable
fun VideosTabContent(
    videos: List<VideoItem>,
    isTablet: Boolean,
    isSearchActive: Boolean,
    onPlayVideo: (VideoItem, List<VideoItem>) -> Unit,
    onEmptyAction: () -> Unit,
    modifier: Modifier = Modifier,
    gridState: LazyGridState = rememberLazyGridState(),
) {
    if (videos.isEmpty()) {
        LibraryEmptyState(
            tab = LibraryTab.VIDEOS,
            isSearchEmpty = isSearchActive,
            isFolderDetail = false,
            onActionClick = onEmptyAction,
            modifier = modifier,
        )
        return
    }

    val coroutineScope = rememberCoroutineScope()
    val showScrollToTop by remember {
        derivedStateOf { gridState.firstVisibleItemIndex > 10 }
    }

    val progress = rememberWatchProgress()
    val resumable = if (isSearchActive) emptyList() else continueWatching(videos, progress)
    LaunchedEffect(resumable.isEmpty()) {
        if (gridState.firstVisibleItemIndex <= 1) gridState.scrollToItem(0)
    }

    val large = LocalConfiguration.current.screenWidthDp >= 840

    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = if (large) 260.dp else if (isTablet) 216.dp else 164.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp + LocalBottomBarInset.current),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier
                .fillMaxSize()
                .lumenHazeSource()
                .testTag("videos_grid"),
        ) {
            if (resumable.isNotEmpty()) {
                item(key = "continue_watching", span = { GridItemSpan(maxLineSpan) }) {
                    ContinueWatchingRow(resumable) { onPlayVideo(it, videos) }
                }
                item(key = "all_videos_heading", span = { GridItemSpan(maxLineSpan) }) {
                    Text("All videos", style = MaterialTheme.typography.titleMedium)
                }
            }
            items(
                items = videos,
                key = { it.id },
                contentType = { "video_card" },
            ) { video ->
                Box(Modifier.animateItem(), propagateMinConstraints = true) {
                    VideoMediaCard(
                        video = video,
                        sharedSource = "videos",
                        onClick = { onPlayVideo(video, videos) },
                    )
                }
            }
        }

        ScrollToTopFab(
            visible = showScrollToTop,
            onClick = {
                coroutineScope.launch { gridState.animateScrollToItem(0) }
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 20.dp + LocalBottomBarInset.current),
        )
    }
}

@Composable
fun MusicTabContent(
    audios: List<AudioItem>,
    isTablet: Boolean,
    isSearchActive: Boolean,
    onPlayAudio: (AudioItem, List<AudioItem>) -> Unit,
    onEmptyAction: () -> Unit,
    modifier: Modifier = Modifier,
    gridState: LazyGridState = rememberLazyGridState(),
    listState: LazyListState = rememberLazyListState(),
) {
    if (audios.isEmpty()) {
        LibraryEmptyState(
            tab = LibraryTab.MUSIC,
            isSearchEmpty = isSearchActive,
            isFolderDetail = false,
            onActionClick = onEmptyAction,
            modifier = modifier,
        )
        return
    }

    val coroutineScope = rememberCoroutineScope()

    if (isTablet) {
        val showScrollToTop by remember {
            derivedStateOf { gridState.firstVisibleItemIndex > 12 }
        }

        Box(modifier = modifier.fillMaxSize()) {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Adaptive(minSize = 310.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp + LocalBottomBarInset.current),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .lumenHazeSource()
                    .testTag("music_grid"),
            ) {
                items(
                    items = audios,
                    key = { it.id },
                    contentType = { "audio_row" },
                ) { track ->
                    Box(Modifier.animateItem(), propagateMinConstraints = true) {
                        AudioMediaRow(
                            track = track,
                            sharedSource = "music",
                            onClick = { onPlayAudio(track, audios) },
                        )
                    }
                }
            }

            ScrollToTopFab(
                visible = showScrollToTop,
                onClick = { coroutineScope.launch { gridState.animateScrollToItem(0) } },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 20.dp + LocalBottomBarInset.current),
            )
        }
    } else {
        val showScrollToTop by remember {
            derivedStateOf { listState.firstVisibleItemIndex > 14 }
        }

        Box(modifier = modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp + LocalBottomBarInset.current),
                verticalArrangement = Arrangement.spacedBy(0.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .lumenHazeSource()
                    .testTag("music_list"),
            ) {
                items(
                    items = audios,
                    key = { it.id },
                    contentType = { "audio_row" },
                ) { track ->
                    Box(Modifier.animateItem(), propagateMinConstraints = true) {
                        AudioMediaRow(
                            track = track,
                            sharedSource = "music",
                            onClick = { onPlayAudio(track, audios) },
                        )
                    }
                }
            }

            ScrollToTopFab(
                visible = showScrollToTop,
                onClick = { coroutineScope.launch { listState.animateScrollToItem(0) } },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = 20.dp + LocalBottomBarInset.current),
            )
        }
    }
}

@Composable
fun FoldersTabContent(
    folders: List<MediaFolder>,
    selectedFolder: MediaFolder?,
    selectedFolderItems: List<MediaItem>,
    isTablet: Boolean,
    isExpandedTwoPane: Boolean,
    isSearchActive: Boolean,
    onSelectFolder: (Long) -> Unit,
    onCloseFolder: () -> Unit,
    onPlayItem: (MediaItem, List<MediaItem>, String) -> Unit,
    onEmptyAction: () -> Unit,
    modifier: Modifier = Modifier,
    foldersGridState: LazyGridState = rememberLazyGridState(),
    folderDetailListState: LazyListState = rememberLazyListState(),
) {
    if (folders.isEmpty()) {
        LibraryEmptyState(
            tab = LibraryTab.FOLDERS,
            isSearchEmpty = isSearchActive,
            isFolderDetail = false,
            onActionClick = onEmptyAction,
            modifier = modifier,
        )
        return
    }

    if (isExpandedTwoPane) {
        LaunchedEffect(folders, selectedFolder) {
            if (selectedFolder == null && folders.isNotEmpty()) {
                onSelectFolder(folders.first().bucketId)
            }
        }

        val fold = rememberFold()
        val density = LocalDensity.current
        var rowX by remember { mutableFloatStateOf(0f) }
        Row(modifier = modifier.fillMaxSize().onGloballyPositioned { rowX = it.positionInWindow().x }) {
            // Split at the hinge when there is one, so nothing sits under it.
            val hinge = fold?.takeIf { it.splitsColumns }
            val leftPane = if (hinge != null) {
                Modifier.width(with(density) { (hinge.bounds.left - rowX).coerceAtLeast(0f).toDp() })
            } else {
                Modifier.weight(0.42f)
            }
            FoldersGrid(
                folders = folders,
                selectedFolderId = selectedFolder?.bucketId,
                isTablet = true,
                gridState = foldersGridState,
                onFolderClick = { onSelectFolder(it.bucketId) },
                modifier = leftPane.fillMaxHeight(),
            )

            if (hinge != null) {
                Spacer(Modifier.width(with(density) { hinge.bounds.width().toDp() }))
            }
            VerticalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                thickness = 1.dp,
            )

            Box(
                modifier = Modifier
                    .weight(0.58f)
                    .fillMaxHeight(),
            ) {
                if (selectedFolder != null) {
                    val folderSource = "folder_${selectedFolder.bucketId}"
                    Column(modifier = Modifier.fillMaxSize()) {
                        FolderDetailSubheader(
                            folder = selectedFolder,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        )
                        FolderMediaItemsList(
                            items = selectedFolderItems,
                            sharedSource = folderSource,
                            isTablet = true,
                            isSearchActive = isSearchActive,
                            listState = folderDetailListState,
                            onPlayItem = { item -> onPlayItem(item, selectedFolderItems, folderSource) },
                            onEmptyAction = onEmptyAction,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    } else {
        BackHandler(enabled = selectedFolder != null) {
            onCloseFolder()
        }

        AnimatedContent(
            targetState = selectedFolder,
            transitionSpec = {
                fadeIn(LumenMotion.StandardSpring) togetherWith fadeOut()
            },
            label = "folder_drill_transition",
            modifier = modifier.fillMaxSize(),
        ) { activeFolder ->
            if (activeFolder == null) {
                val coroutineScope = rememberCoroutineScope()
                val showScrollToTop by remember {
                    derivedStateOf { foldersGridState.firstVisibleItemIndex > 10 }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    FoldersGrid(
                        folders = folders,
                        selectedFolderId = null,
                        isTablet = isTablet,
                        gridState = foldersGridState,
                        onFolderClick = { onSelectFolder(it.bucketId) },
                        modifier = Modifier.fillMaxSize(),
                    )
                    ScrollToTopFab(
                        visible = showScrollToTop,
                        onClick = { coroutineScope.launch { foldersGridState.animateScrollToItem(0) } },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 20.dp, bottom = 20.dp + LocalBottomBarInset.current),
                    )
                }
            } else {
                val folderSource = "folder_${activeFolder.bucketId}"
                FolderMediaItemsList(
                    items = selectedFolderItems,
                    sharedSource = folderSource,
                    isTablet = isTablet,
                    isSearchActive = isSearchActive,
                    listState = folderDetailListState,
                    onPlayItem = { item -> onPlayItem(item, selectedFolderItems, folderSource) },
                    onEmptyAction = onEmptyAction,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun FoldersGrid(
    folders: List<MediaFolder>,
    selectedFolderId: Long?,
    isTablet: Boolean,
    gridState: LazyGridState,
    onFolderClick: (MediaFolder) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = if (isTablet) 196.dp else 160.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp + LocalBottomBarInset.current),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.lumenHazeSource().testTag("folders_grid"),
    ) {
        items(
            items = folders,
            key = { it.bucketId },
            contentType = { "folder_card" },
        ) { folder ->
            Box(Modifier.animateItem(), propagateMinConstraints = true) {
                FolderMediaCard(
                    folder = folder,
                    isSelected = selectedFolderId == folder.bucketId,
                    onClick = { onFolderClick(folder) },
                )
            }
        }
    }
}

@Composable
private fun FolderDetailSubheader(
    folder: MediaFolder,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color.Transparent,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Ph.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = folderCountSummary(folder),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FolderMediaItemsList(
    items: List<MediaItem>,
    sharedSource: String,
    isTablet: Boolean,
    isSearchActive: Boolean,
    onPlayItem: (MediaItem) -> Unit,
    onEmptyAction: () -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    if (items.isEmpty()) {
        LibraryEmptyState(
            tab = LibraryTab.FOLDERS,
            isSearchEmpty = isSearchActive,
            isFolderDetail = true,
            onActionClick = onEmptyAction,
            modifier = modifier,
        )
        return
    }

    val coroutineScope = rememberCoroutineScope()
    val showScrollToTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 12 }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = if (isTablet) 20.dp else 16.dp,
                end = if (isTablet) 20.dp else 16.dp,
                top = 8.dp,
                bottom = 96.dp + LocalBottomBarInset.current,
            ),
            verticalArrangement = Arrangement.spacedBy(0.dp),
            modifier = Modifier
                .fillMaxSize()
                .lumenHazeSource()
                .testTag("folder_detail_list"),
        ) {
            items(
                items = items,
                key = { "${it::class.simpleName}_${it.id}" },
                contentType = { if (it is VideoItem) "folder_video" else "folder_audio" },
            ) { item ->
                Box(Modifier.animateItem(), propagateMinConstraints = true) {
                    when (item) {
                        is VideoItem -> CompactVideoRow(
                            video = item,
                            sharedSource = sharedSource,
                            onClick = { onPlayItem(item) },
                        )
                        is AudioItem -> AudioMediaRow(
                            track = item,
                            sharedSource = sharedSource,
                            onClick = { onPlayItem(item) },
                        )
                    }
                }
            }
        }

        ScrollToTopFab(
            visible = showScrollToTop,
            onClick = { coroutineScope.launch { listState.animateScrollToItem(0) } },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 20.dp + LocalBottomBarInset.current),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoMediaCard(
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
                onLongClick = { ItemActions.target = video },
                interactionSource = interactionSource,
                indication = ripple(color = MaterialTheme.colorScheme.primary),
                onClick = {
                    haptics.click()
                    onClick()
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
                .clip(RoundedCornerShape(20.dp)),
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
            text = video.title,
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
private fun CompactVideoRow(
    video: VideoItem,
    sharedSource: String,
    onClick: () -> Unit,
) {
    val haptics = rememberLumenHaptics()
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .rowDivider(122.dp)
            .lumenPressScale(interactionSource, pressedScale = 0.98f)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onLongClick = { ItemActions.target = video },
                interactionSource = interactionSource,
                indication = ripple(color = MaterialTheme.colorScheme.primary),
                onClick = {
                    haptics.click()
                    onClick()
                },
            )
            .testTag("compact_video_row_${video.id}"),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 10.dp),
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
                WatchBar(video, Modifier.align(Alignment.BottomCenter))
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
                    text = video.title,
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
                    .size(22.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AudioMediaRow(
    track: AudioItem,
    sharedSource: String,
    onClick: () -> Unit,
) {
    val haptics = rememberLumenHaptics()
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .rowDivider(78.dp)
            .lumenPressScale(interactionSource, pressedScale = 0.98f)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onLongClick = { ItemActions.target = track },
                interactionSource = interactionSource,
                indication = ripple(color = MaterialTheme.colorScheme.primary),
                onClick = {
                    haptics.click()
                    onClick()
                },
            )
            .testTag("audio_row_${track.id}"),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 10.dp),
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

            Column(horizontalAlignment = Alignment.End) {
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

@Composable
private fun FolderMediaCard(
    folder: MediaFolder,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val haptics = rememberLumenHaptics()
    val interactionSource = remember { MutableInteractionSource() }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .lumenPressScale(interactionSource)
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = MaterialTheme.colorScheme.primary),
                onClick = {
                    haptics.click()
                    onClick()
                },
            )
            .testTag("folder_card_${folder.bucketId}"),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
        color = Color.Transparent,
    ) {
        Column(modifier = Modifier.padding(bottom = 4.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(coverTint())
                    .then(
                        if (isSelected) {
                            Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp))
                        } else {
                            Modifier
                        },
                    ),
            ) {
                val previews = folder.previewItems
                when {
                    previews.isEmpty() -> {
                        Icon(
                            imageVector = Ph.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .size(38.dp)
                                .align(Alignment.Center),
                        )
                    }
                    previews.size == 1 -> {
                        MediaThumbnail(
                            item = previews[0],
                            shape = RoundedCornerShape(20.dp),
                            targetSizePx = 360,
                            fallbackIconSize = 30.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    else -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                MediaThumbnail(
                                    item = previews[0],
                                    shape = RoundedCornerShape(6.dp),
                                    targetSizePx = 200,
                                    fallbackIconSize = 20.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                )
                                MediaThumbnail(
                                    item = previews[1],
                                    shape = RoundedCornerShape(6.dp),
                                    targetSizePx = 200,
                                    fallbackIconSize = 20.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                )
                            }
                            if (previews.size >= 3) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    MediaThumbnail(
                                        item = previews[2],
                                        shape = RoundedCornerShape(6.dp),
                                        targetSizePx = 200,
                                        fallbackIconSize = 20.dp,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                    )
                                    if (previews.size >= 4) {
                                        MediaThumbnail(
                                            item = previews[3],
                                            shape = RoundedCornerShape(6.dp),
                                            targetSizePx = 200,
                                            fallbackIconSize = 20.dp,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight(),
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = "+${folder.totalItemCount - 3}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                    shape = RoundedCornerShape(50),
                    color = LumenCharcoal.copy(alpha = 0.90f),
                ) {
                    Text(
                        text = "${folder.totalItemCount}",
                        style = MaterialTheme.typography.labelMedium,
                        color = LumenCream,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = folder.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp),
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = folderCountSummary(folder),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

@Composable
private fun ScrollToTopFab(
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

@Composable
private fun folderCountSummary(folder: MediaFolder): String {
    val watched = com.example.ui.components.rememberWatched()
    val done = folder.items.count { it is VideoItem && it.id in watched }
    val parts = buildList {
        if (done > 0) add("$done of ${folder.videoCount} watched")
        if (folder.videoCount > 0) {
            add("${folder.videoCount} ${if (folder.videoCount == 1) "video" else "videos"}")
        }
        if (folder.audioCount > 0) {
            add("${folder.audioCount} ${if (folder.audioCount == 1) "track" else "tracks"}")
        }
        add(folder.formattedTotalSize)
    }
    return parts.joinToString(" • ")
}
