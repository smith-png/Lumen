package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.example.ui.components.ItemActions
import com.example.ui.components.SelectionHeader
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.LibraryTab
import com.example.model.PermissionStatus
import com.example.ui.components.LibraryLoadingState
import com.example.ui.components.LibraryTopHeader
import com.example.ui.components.PartialAccessBanner
import com.example.ui.components.PlaylistTab
import com.example.ui.components.PlaylistsTabContent
import com.example.viewmodel.LumenUiState
import com.example.viewmodel.LumenViewModel

@Composable
internal fun LibraryMainBody(
    uiState: LumenUiState,
    isTablet: Boolean,
    isExpandedTwoPane: Boolean,
    scrollStates: LibraryScrollStates,
    onRequestFullPermissions: () -> Unit,
    onOpenSortSheet: () -> Unit,
    viewModel: LumenViewModel,
    modifier: Modifier = Modifier,
    onHeaderSettings: (() -> Unit)? = null,
) {
    Column(modifier = modifier) {
        LaunchedEffect(uiState.activeTab, uiState.selectedFolder?.bucketId) { ItemActions.clear() }
        if (ItemActions.selecting) {
            SelectionHeader(viewModel, playing = uiState.playbackSession != null)
        } else {
            LibraryTopHeader(
                onOpenSettings = onHeaderSettings,
                activeTab = uiState.activeTab,
                selectedFolder = uiState.selectedFolder,
                isTwoPaneTablet = isExpandedTwoPane,
                searchQuery = uiState.searchQuery,
                isSearchExpanded = uiState.isSearchExpanded,
                sortField = uiState.sortField,
                sortOrder = uiState.sortOrder,
                isRefreshing = uiState.isRefreshing,
                onBackFromFolder = { viewModel.closeFolder() },
                onToggleSearch = { viewModel.setSearchExpanded(!uiState.isSearchExpanded) },
                onSearchQueryChange = { viewModel.updateSearchQuery(it) },
                onClearSearch = { viewModel.clearSearch() },
                onOpenSortSheet = onOpenSortSheet,
                onToggleSortOrder = { viewModel.toggleSortOrder() },
                onRefresh = { viewModel.rescanLibrary() },
                onNewPlaylist = { PlaylistTab.creating = true },
            )
        }

        if (uiState.permissionStatus == PermissionStatus.PARTIAL) {
            PartialAccessBanner(onAllowAllClick = onRequestFullPermissions)
        }

        if (uiState.isInitialLoading) {
            LibraryLoadingState(
                isTablet = isTablet,
                modifier = Modifier.weight(1f),
            )
        } else {
            val isSearchActive = uiState.searchQuery.isNotBlank()
            val emptyAction: () -> Unit = {
                if (isSearchActive) {
                    viewModel.clearSearch()
                } else {
                    viewModel.rescanLibrary()
                }
            }

            AnimatedContent(
                targetState = uiState.activeTab,
                transitionSpec = {
                    val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    (slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { dir * it / 5 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { -dir * it / 5 } + fadeOut(tween(120)))
                },
                label = "library_tab_switch",
                modifier = Modifier.weight(1f),
            ) { tab ->
                when (tab) {
                    LibraryTab.VIDEOS -> {
                        VideosTabContent(
                            videos = uiState.videos,
                            isTablet = isTablet,
                            isSearchActive = isSearchActive,
                            gridState = scrollStates.videosGridState,
                            onPlayVideo = { video, queue -> viewModel.playMedia(video, queue, "videos") },
                            onEmptyAction = emptyAction,
                        )
                    }

                    LibraryTab.MUSIC -> {
                        MusicTabContent(
                            audios = uiState.audios,
                            isTablet = isTablet,
                            isSearchActive = isSearchActive,
                            gridState = scrollStates.musicGridState,
                            onPlayAudio = { track, queue -> viewModel.playMedia(track, queue, "music") },
                            onEmptyAction = emptyAction,
                        )
                    }

                    LibraryTab.PLAYLISTS -> {
                        PlaylistsTabContent(
                            viewModel = viewModel,
                            isTablet = isTablet,
                            searchQuery = uiState.searchQuery,
                        )
                    }

                    LibraryTab.FOLDERS -> {
                        FoldersTabContent(
                            folders = uiState.folders,
                            selectedFolder = uiState.selectedFolder,
                            selectedFolderItems = uiState.selectedFolderItems,
                            isTablet = isTablet,
                            isExpandedTwoPane = isExpandedTwoPane,
                            isSearchActive = isSearchActive,
                            foldersGridState = scrollStates.foldersGridState,
                            folderDetailListState = scrollStates.folderDetailListState,
                            onSelectFolder = { id -> viewModel.openFolder(id) },
                            onCloseFolder = { viewModel.closeFolder() },
                            onPlayItem = { item, queue, source -> viewModel.playMedia(item, queue, source) },
                            onEmptyAction = emptyAction,
                        )
                    }
                }
            }
        }
    }
}
