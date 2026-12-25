package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.LibraryTab
import com.example.model.VideoItem
import com.example.ui.components.ContinueWatchingRow
import com.example.ui.components.LibraryEmptyState
import com.example.ui.components.LocalBottomBarInset
import com.example.ui.components.continueWatching
import com.example.ui.components.lumenHazeSource
import com.example.ui.components.rememberWatchProgress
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
