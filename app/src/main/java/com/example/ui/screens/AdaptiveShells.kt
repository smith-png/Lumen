package com.example.ui.screens

import com.example.ui.components.LocalHeaderInset
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
import com.example.ui.components.LocalOpenMenu
import com.example.ui.components.AppMenuButton
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.model.LibraryTab
import com.example.ui.components.LocalBottomBarInset
import com.example.ui.components.LocalHazeState
import com.example.ui.components.LumenEmblem
import com.example.ui.icons.Ph
import com.example.viewmodel.LumenUiState
import com.example.viewmodel.LumenViewModel
import dev.chrisbanes.haze.rememberHazeState
import com.example.monitor.ResourceMonitor

@Composable
internal fun PhoneAdaptiveShell(
    uiState: LumenUiState,
    scrollStates: LibraryScrollStates,
    onSelectTab: (LibraryTab) -> Unit,
    onRequestFullPermissions: () -> Unit,
    onOpenSortSheet: () -> Unit,
    miniPlayerBar: @Composable () -> Unit,
    onOpenSettings: (SettingsPage) -> Unit,
    viewModel: LumenViewModel,
) {
    val hazeState = rememberHazeState()
    CompositionLocalProvider(LocalHazeState provides hazeState) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars,
        bottomBar = {
            // Only the navigation is opaque; lists scroll behind the floating mini player.
            Column {
                miniPlayerBar()
                Column(Modifier.background(MaterialTheme.colorScheme.background)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .fillMaxWidth()
                        .height(64.dp)
                        .testTag("phone_bottom_nav"),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LibraryTab.entries.forEach { tab ->
                        val selected = tab == uiState.activeTab
                        RailPill(tabIcon(tab, selected), stringResource(tabLabelRes(tab)), selected,
                            "nav_tab_${tab.name.lowercase()}") { onSelectTab(tab) }
                    }
                }
                }
            }
        },
    ) { innerPadding ->
        CompositionLocalProvider(LocalBottomBarInset provides innerPadding.calculateBottomPadding()) {
        LibraryMainBody(
            onHeaderSettings = { onOpenSettings(SettingsPage.ROOT) },
            uiState = uiState,
            isTablet = false,
            isExpandedTwoPane = false,
            scrollStates = scrollStates,
            onRequestFullPermissions = onRequestFullPermissions,
            onOpenSortSheet = onOpenSortSheet,
            viewModel = viewModel,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
        )
        }
    }
    }
}

/** The library inside the tablet panel. The rail around it is [TabletRailFrame]. */
@Composable
internal fun TabletAdaptiveShell(
    uiState: LumenUiState,
    isExpandedTwoPane: Boolean,
    scrollStates: LibraryScrollStates,
    onRequestFullPermissions: () -> Unit,
    onOpenSortSheet: () -> Unit,
    miniPlayerBar: @Composable () -> Unit,
    viewModel: LumenViewModel,
) {
    val hazeState = rememberHazeState()
    // Height of the mini player plus the system bar, so lists can scroll behind both.
    var bottomInsetPx by remember { mutableStateOf(0) }
    val bottomInset = with(LocalDensity.current) { bottomInsetPx.toDp() }
    CompositionLocalProvider(LocalHazeState provides hazeState) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            CompositionLocalProvider(LocalBottomBarInset provides bottomInset) {
                LibraryMainBody(
                    uiState = uiState,
                    isTablet = true,
                    isExpandedTwoPane = isExpandedTwoPane,
                    scrollStates = scrollStates,
                    onRequestFullPermissions = onRequestFullPermissions,
                    onOpenSortSheet = onOpenSortSheet,
                    viewModel = viewModel,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 4.dp, top = 6.dp, end = 4.dp),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { bottomInsetPx = it.height },
            ) {
                miniPlayerBar()
            }
        }
    }
}

/** One icon-only rail destination; the pill marks the selected one. */
@Composable
private fun RailPill(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(width = 56.dp, height = 46.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Transparent)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun SettingsPill(onOpenSettings: (SettingsPage) -> Unit) {
    var update by remember { mutableStateOf(false) }
    var monitor by remember { mutableStateOf(false) }
    val tablet = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (tablet) {
            if (com.example.together.Together.available) {
                RailPill(Ph.UsersThree, "Join room", false, "join_room_button") { com.example.together.Together.joinCode = "" }
            }
            val waiting = com.example.update.updateStatus(com.example.update.Updater.state) != null
            RailPill(com.example.update.UpdateIcon, "Update", waiting, "update_button") { update = true }
            RailPill(Ph.Gauge, "Resource monitor", ResourceMonitor.pinned != null, "monitor_button") { monitor = true }
        }
        RailPill(Ph.GearSix, "Settings", false, "settings_button") { onOpenSettings(SettingsPage.ROOT) }
    }
    if (update) com.example.update.UpdateOverlay { update = false }
    if (monitor) ResourceMonitorOverlay { monitor = false }
}

private fun tabIcon(tab: LibraryTab, selected: Boolean): ImageVector = when (tab) {
    LibraryTab.VIDEOS -> if (selected) Ph.FilmStripFill else Ph.FilmStrip
    LibraryTab.MUSIC -> if (selected) Ph.MusicNoteFill else Ph.MusicNote
    LibraryTab.FOLDERS -> if (selected) Ph.FolderFill else Ph.Folder
    LibraryTab.PLAYLISTS -> Ph.Playlist
}

private fun tabLabelRes(tab: LibraryTab): Int = when (tab) {
    LibraryTab.VIDEOS -> R.string.tab_videos
    LibraryTab.MUSIC -> R.string.tab_music
    LibraryTab.FOLDERS -> R.string.tab_folders
    LibraryTab.PLAYLISTS -> R.string.tab_playlists
}

/**
 * The tablet rail and panel. It stays put while the page inside changes: the icons between the
 * logo and Settings crossfade when moving between the library and the other modules.
 * [bare] gives a game or immersive view the whole screen.
 */
@Composable
internal fun TabletRailFrame(
    bare: Boolean,
    current: HomeModule,
    activeTab: LibraryTab,
    onSelectTab: (LibraryTab) -> Unit,
    onModule: (HomeModule) -> Unit,
    onHome: () -> Unit,
    onOpenSettings: (SettingsPage) -> Unit,
    content: @Composable () -> Unit,
) {
    // The frame around the content panel sits one step away from the page colour.
    val frame = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) {
        MaterialTheme.colorScheme.surfaceContainerLowest
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val panelShape = RoundedCornerShape(24.dp)
    val openMenu = LocalOpenMenu.current
    // No Surface here, so text colour has to be set or it defaults to black.
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        Row(
            Modifier.fillMaxSize().background(frame).then(
                if (bare) Modifier else Modifier.windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
            ),
        ) {
            if (!bare) {
                Column(
                    Modifier.width(80.dp).fillMaxHeight().padding(vertical = 8.dp).testTag("tablet_nav_rail"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // The Lumen mark opens the menu.
                    AppMenuButton(Modifier.padding(top = 4.dp, bottom = 16.dp))
                    Crossfade(current == HomeModule.MEDIA, Modifier.weight(1f), tween(280), label = "rail") { media ->
                        Column(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (media) {
                                LibraryTab.entries.forEach { tab ->
                                    val selected = tab == activeTab
                                    RailPill(tabIcon(tab, selected), stringResource(tabLabelRes(tab)), selected,
                                        "rail_tab_${tab.name.lowercase()}") { onSelectTab(tab) }
                                }
                            } else {
                                RailPill(Ph.House, "Home", false, "rail_home", onHome)
                                HomeModule.shown.forEach { module ->
                                    RailPill(moduleIcon(module), module.title, module == current,
                                        "rail_${module.name.lowercase()}") { onModule(module) }
                                }
                            }
                        }
                    }
                    SettingsPill(onOpenSettings)
                }
            }
            Box(
                Modifier.weight(1f).fillMaxHeight().then(
                    if (bare) Modifier else Modifier.padding(top = 4.dp, end = 8.dp, bottom = 8.dp)
                        // Content sits inside the border, so bright scenes can't bleed past its curved edge.
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, panelShape)
                        .padding(1.dp)
                        .clip(RoundedCornerShape(23.dp)),
                ),
            ) {
                // The rail already has the menu button, so pages leave theirs out.
                CompositionLocalProvider(
                    LocalOpenMenu provides if (bare) openMenu else null,
                    LocalHeaderInset provides if (bare) PaddingValues(0.dp) else PaddingValues(start = 4.dp, top = 6.dp, end = 4.dp),
                    content = content,
                )
            }
        }
    }
}
