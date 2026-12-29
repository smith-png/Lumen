package com.example.ui.screens

import com.example.ui.components.LibraryLayout
import com.example.ui.components.LayoutButton
import com.example.ui.components.cells
import com.example.ui.components.rememberLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AudioItem
import com.example.model.LibraryTab
import com.example.model.MediaFolder
import com.example.model.MediaItem
import com.example.model.VideoItem
import com.example.ui.components.LibraryEmptyState
import com.example.ui.components.LocalBottomBarInset
import com.example.ui.components.LumenMotion
import com.example.ui.components.MediaThumbnail
import com.example.ui.components.coverTint
import com.example.ui.components.lumenHazeSource
import com.example.ui.components.lumenPressScale
import com.example.ui.components.rememberFold
import com.example.ui.components.rememberLumenHaptics
import com.example.ui.components.splitsColumns
import com.example.ui.icons.Ph
import com.example.ui.theme.LumenCharcoal
import com.example.ui.theme.LumenCream
import kotlinx.coroutines.launch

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
    folderDetailListState: LazyGridState = rememberLazyGridState(),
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
    val layout = rememberLayout("folders")
    LazyVerticalGrid(
        state = gridState,
        columns = layout.cells(isTablet),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp + LocalBottomBarInset.current),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.lumenHazeSource().testTag("folders_grid"),
    ) {
        items(
            items = folders,
            key = { it.bucketId },
            contentType = { layout },
        ) { folder ->
            Box(Modifier.animateItem(), propagateMinConstraints = true) {
                FolderMediaCard(
                    folder = folder,
                    layout = layout,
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
            LayoutButton("folder")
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
    listState: LazyGridState = rememberLazyGridState(),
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
    val layout = rememberLayout("folder")

    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = listState,
            columns = layout.cells(isTablet),
            contentPadding = PaddingValues(
                start = if (isTablet) 20.dp else 16.dp,
                end = if (isTablet) 20.dp else 16.dp,
                top = 8.dp,
                bottom = 96.dp + LocalBottomBarInset.current,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(if (layout == LibraryLayout.LIST) 0.dp else 20.dp),
            modifier = Modifier
                .fillMaxSize()
                .lumenHazeSource()
                .testTag("folder_detail_list"),
        ) {
            items(
                items = items,
                key = { "${it::class.simpleName}_${it.id}" },
                contentType = { "${layout}_${it is VideoItem}" },
            ) { item ->
                Box(Modifier.animateItem(), propagateMinConstraints = true) {
                    MediaTile(item, layout, sharedSource) { onPlayItem(item) }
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

@Composable
private fun FolderMediaCard(
    folder: MediaFolder,
    layout: LibraryLayout,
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
        if (layout == LibraryLayout.LIST) {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 84.dp, height = 60.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(coverTint())
                        .then(
                            if (isSelected) {
                                Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp))
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    val first = folder.previewItems.firstOrNull()
                    if (first != null) {
                        MediaThumbnail(item = first, shape = RoundedCornerShape(14.dp), targetSizePx = 200, modifier = Modifier.fillMaxSize())
                    } else {
                        Icon(Ph.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        folder.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        folderCountSummary(folder),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else Column(modifier = Modifier.padding(bottom = 4.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(if (layout == LibraryLayout.CARD) 16f / 9f else 4f / 3f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(coverTint())
                    .then(
                        if (isSelected) {
                            Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp))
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
