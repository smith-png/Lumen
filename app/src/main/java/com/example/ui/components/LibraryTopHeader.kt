package com.example.ui.components

import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Timer
import com.example.ui.components.LumenChip
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import com.example.ui.icons.Ph
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.LibraryTab
import com.example.model.MediaFolder
import com.example.model.SortField
import com.example.model.SortOrder

@Composable
fun LibraryTopHeader(
    activeTab: LibraryTab,
    selectedFolder: MediaFolder?,
    isTwoPaneTablet: Boolean,
    searchQuery: String,
    isSearchExpanded: Boolean,
    sortField: SortField,
    sortOrder: SortOrder,
    isRefreshing: Boolean,
    onBackFromFolder: () -> Unit,
    onToggleSearch: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onOpenSortSheet: () -> Unit,
    onToggleSortOrder: () -> Unit,
    onRefresh: () -> Unit,
    onNewPlaylist: () -> Unit,
    modifier: Modifier = Modifier,
    // Set on the bottom-bar layout; the side rail has its own Settings and timer.
    onOpenSettings: (() -> Unit)? = null,
) {
    val haptics = rememberLumenHaptics()
    val showFolderBack = activeTab == LibraryTab.FOLDERS && selectedFolder != null && !isTwoPaneTablet

    var manualSpin by remember { mutableStateOf(false) }
    val spinning = manualSpin || isRefreshing
    val refreshRotation = remember { Animatable(0f) }
    LaunchedEffect(manualSpin) {
        if (manualSpin) {
            delay(500)
            manualSpin = false
        }
    }
    LaunchedEffect(spinning) {
        while (spinning) {
            refreshRotation.snapTo(0f)
            refreshRotation.animateTo(360f, tween(durationMillis = 500, easing = LinearEasing))
        }
        refreshRotation.snapTo(0f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = 10.dp, bottom = 6.dp),
    ) {
        // Top bar: title or search field, then the actions.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(start = if (showFolderBack || isSearchExpanded) 4.dp else 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isSearchExpanded) {
                IconButton(
                    onClick = {
                        haptics.tick()
                        onToggleSearch()
                    },
                    modifier = Modifier.testTag("search_toggle_button"),
                ) {
                    Icon(Ph.ArrowLeft, contentDescription = stringResource(R.string.cd_search))
                }
                LibrarySearchBar(
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange,
                    onClear = {
                        haptics.tick()
                        onClearSearch()
                    },
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
            } else {
                if (showFolderBack) {
                    IconButton(
                        onClick = {
                            haptics.tick()
                            onBackFromFolder()
                        },
                        modifier = Modifier.testTag("folder_back_button"),
                    ) {
                        Icon(Ph.ArrowLeft, contentDescription = stringResource(R.string.cd_back_to_folders))
                    }
                }
                Text(
                    text = if (showFolderBack && selectedFolder != null) {
                        selectedFolder.name
                    } else {
                        stringResource(
                            when (activeTab) {
                                LibraryTab.VIDEOS -> R.string.tab_videos
                                LibraryTab.MUSIC -> R.string.tab_music
                                LibraryTab.FOLDERS -> R.string.tab_folders
                                LibraryTab.PLAYLISTS -> R.string.tab_playlists
                            },
                        )
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        haptics.tick()
                        onToggleSearch()
                    },
                    modifier = Modifier.testTag("search_toggle_button"),
                ) {
                    Icon(
                        Ph.MagnifyingGlass,
                        contentDescription = stringResource(R.string.cd_search),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            if (activeTab == LibraryTab.PLAYLISTS) {
                IconButton(
                    onClick = {
                        haptics.tick()
                        onNewPlaylist()
                    },
                    modifier = Modifier.testTag("new_playlist_button"),
                ) {
                    Icon(
                        Ph.Plus,
                        contentDescription = "New playlist",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            } else if (onOpenSettings == null) {
                IconButton(
                    onClick = {
                        haptics.tick()
                        manualSpin = true
                        onRefresh()
                    },
                    enabled = !spinning,
                    modifier = Modifier.testTag("refresh_library_button"),
                ) {
                    Icon(
                        imageVector = Ph.ArrowsClockwise,
                        contentDescription = stringResource(R.string.cd_refresh),
                        tint = if (spinning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.graphicsLayer { rotationZ = refreshRotation.value },
                    )
                }
            }
            if (onOpenSettings != null && !isSearchExpanded) {
                HeaderTools(onOpenSettings)
            }
        }

        // Playlists are ordered by hand, so they have no sort row.
        if (activeTab != LibraryTab.PLAYLISTS) {
            // Sort sits just above the list it sorts.
            SortRow(
                layoutPage = when {
                    activeTab == LibraryTab.VIDEOS -> "videos"
                    activeTab == LibraryTab.MUSIC -> "music"
                    showFolderBack -> "folder"
                    else -> "folders"
                },
                sortField = sortField,
                sortOrder = sortOrder,
                onOpenSortSheet = {
                    haptics.tick()
                    onOpenSortSheet()
                },
                onToggleOrder = {
                    haptics.tick()
                    onToggleSortOrder()
                },
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
    }
}

@Composable
private fun LibrarySearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Surface(
        modifier = modifier.height(48.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("search_input_field"),
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.testTag("clear_search_button"),
                ) {
                    Icon(
                        imageVector = Ph.X,
                        contentDescription = stringResource(R.string.cd_clear_search),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SortRow(
    layoutPage: String,
    sortField: SortField,
    sortOrder: SortOrder,
    onOpenSortSheet: () -> Unit,
    onToggleOrder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = sortFieldLabel(sortField),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onOpenSortSheet)
                .padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)
                .testTag("sort_pill_button"),
        )
        IconButton(onClick = onToggleOrder, modifier = Modifier.size(36.dp).testTag("sort_direction_toggle")) {
            Icon(
                imageVector = if (sortOrder == SortOrder.DESCENDING) Ph.ArrowDown else Ph.ArrowUp,
                contentDescription = stringResource(
                    if (sortOrder == SortOrder.DESCENDING) R.string.sort_order_desc else R.string.sort_order_asc,
                ),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
        LayoutButton(layoutPage)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortBottomSheet(
    currentField: SortField,
    currentOrder: SortOrder,
    onSelectField: (SortField) -> Unit,
    onSelectOrder: (SortOrder) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = rememberLumenHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = stringResource(R.string.sort_sheet_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LumenChip(label = stringResource(R.string.sort_order_desc),
                    selected = currentOrder == SortOrder.DESCENDING,
                    icon = Ph.ArrowDown,
                    onClick = {
                        haptics.tick()
                        onSelectOrder(SortOrder.DESCENDING)
                    },
                    modifier = Modifier.weight(1f),
                )
                LumenChip(label = stringResource(R.string.sort_order_asc),
                    selected = currentOrder == SortOrder.ASCENDING,
                    icon = Ph.ArrowUp,
                    onClick = {
                        haptics.tick()
                        onSelectOrder(SortOrder.ASCENDING)
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            SortField.entries.forEach { field ->
                val isSelected = field == currentField
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .clickable {
                            haptics.click()
                            onSelectField(field)
                            onDismiss()
                        }
                        .testTag("sort_option_${field.name.lowercase()}"),
                    shape = RoundedCornerShape(24.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = sortFieldLabel(field),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Ph.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun sortFieldLabel(field: SortField): String = when (field) {
    SortField.DATE_MODIFIED -> stringResource(R.string.sort_date)
    SortField.NAME -> stringResource(R.string.sort_name)
    SortField.DURATION -> stringResource(R.string.sort_duration)
    SortField.SIZE -> stringResource(R.string.sort_size)
}

/** Pomodoro and Settings. Holding Settings opens Phone info. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HeaderTools(onOpenSettings: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { com.example.timer.Pomodoro.load(context) }
    val running = com.example.timer.Pomodoro.endAt > 0L
    if (com.example.share.ShareActivity.supported) {
        IconButton(onClick = { com.example.share.ShareActivity.open(context) }) {
            Icon(
                androidx.compose.material.icons.Icons.Outlined.SwapVert,
                contentDescription = "Nearby Share",
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
    IconButton(onClick = {
        context.startActivity(android.content.Intent(context, com.example.timer.PomodoroActivity::class.java))
    }) {
        Icon(
            androidx.compose.material.icons.Icons.Outlined.Timer,
            contentDescription = "Pomodoro",
            tint = if (running) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
    androidx.compose.foundation.layout.Box(
        Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
            .combinedClickable(
                onLongClick = {
                    if (!com.example.ui.screens.openPhoneInfo(context)) onOpenSettings()
                },
                onClick = onOpenSettings,
            )
            .testTag("settings_button"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Ph.GearSix, contentDescription = "Settings", tint = MaterialTheme.colorScheme.onSurface)
    }
}
