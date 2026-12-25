package com.example.ui.screens

import com.example.ui.components.LibraryLayout
import com.example.ui.components.cells
import com.example.ui.components.rememberLayout
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AudioItem
import com.example.model.LibraryTab
import com.example.ui.components.LibraryEmptyState
import com.example.ui.components.LocalBottomBarInset
import com.example.ui.components.lumenHazeSource
import kotlinx.coroutines.launch

@Composable
fun MusicTabContent(
    audios: List<AudioItem>,
    isTablet: Boolean,
    isSearchActive: Boolean,
    onPlayAudio: (AudioItem, List<AudioItem>) -> Unit,
    onEmptyAction: () -> Unit,
    modifier: Modifier = Modifier,
    gridState: LazyGridState = rememberLazyGridState(),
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

    val layout = rememberLayout("music")
    val showScrollToTop by remember {
        derivedStateOf { gridState.firstVisibleItemIndex > 12 }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = gridState,
            columns = layout.cells(isTablet),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp + LocalBottomBarInset.current),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(if (layout == LibraryLayout.LIST) 0.dp else 20.dp),
            modifier = Modifier
                .fillMaxSize()
                .lumenHazeSource()
                .testTag(if (layout == LibraryLayout.LIST && !isTablet) "music_list" else "music_grid"),
        ) {
            items(
                items = audios,
                key = { it.id },
                contentType = { layout },
            ) { track ->
                Box(Modifier.animateItem(), propagateMinConstraints = true) {
                    MediaTile(track, layout, "music") { onPlayAudio(track, audios) }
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
}
