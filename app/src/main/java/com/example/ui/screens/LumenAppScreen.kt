package com.example.ui.screens

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.material3.LocalContentColor
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.Icons
import com.example.ui.components.ItemActions
import com.example.ui.components.PlaylistUi
import androidx.compose.material3.windowsizeclass.WindowHeightSizeClass
import com.example.ui.components.splitsColumns
import com.example.ui.components.rememberFold
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.layout.Arrangement
import com.example.ui.components.LocalBottomBarInset
import com.example.ui.components.LocalHazeState
import com.example.ui.components.lumenGlass
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import com.example.ui.icons.Ph
import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.R
import com.example.data.PlayerPrefs
import com.example.model.AudioItem
import com.example.model.LibraryTab
import com.example.model.PermissionStatus
import com.example.model.VideoItem
import com.example.playback.LumenPlaybackService
import com.example.ui.components.LibraryLoadingState
import com.example.ui.components.LibraryTopHeader
import com.example.ui.components.LocalAnimatedVisibilityScope
import com.example.ui.components.LocalSharedTransitionScope
import com.example.ui.components.LumenEmblem
import com.example.ui.components.LumenMotion
import com.example.ui.components.MediaThumbnail
import com.example.ui.components.PartialAccessBanner
import com.example.ui.components.PermissionGateScreen
import com.example.ui.components.SortBottomSheet
import com.example.ui.components.areSystemAnimationsEnabled
import com.example.ui.components.rememberLumenHaptics
import com.example.ui.player.LumenPlayerOverlay
import com.example.ui.player.buildExoMediaItem
import com.example.viewmodel.LumenUiState
import com.example.viewmodel.LumenViewModel
import com.example.viewmodel.PlaybackSession

private class LibraryScrollStates(
    val videosGridState: LazyGridState,
    val musicGridState: LazyGridState,
    val musicListState: LazyListState,
    val foldersGridState: LazyGridState,
    val folderDetailListState: LazyListState,
)

@OptIn(ExperimentalSharedTransitionApi::class, UnstableApi::class)
@Composable
fun LumenAppScreen(
    windowSizeClass: WindowSizeClass,
    viewModel: LumenViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    val haptics = rememberLumenHaptics()

    val isTablet = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact
    val fold = rememberFold()
    // Never two panes on a short (phone landscape) window; a book-style hinge always gets two.
    val isExpandedTwoPane = windowSizeClass.heightSizeClass != WindowHeightSizeClass.Compact &&
        (windowSizeClass.widthSizeClass == WindowWidthSizeClass.Expanded || (isTablet && fold.splitsColumns))

    var showSortSheet by remember { mutableStateOf(false) }
    var settingsPage by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    // Saveable, so the splash plays on a fresh launch and not when the activity is recreated.
    var splashDismissed by rememberSaveable { mutableStateOf(false) }
    var splashPlayed by remember { mutableStateOf(false) }
    val animationsEnabled = remember(context) { areSystemAnimationsEnabled(context) }

    LaunchedEffect(uiState.permissionStatus, splashPlayed) {
        if (splashPlayed && uiState.permissionStatus != PermissionStatus.CHECKING) {
            splashDismissed = true
        }
    }

    var mediaController by remember { mutableStateOf<MediaController?>(null) }
    var preparedSessionId by remember { mutableStateOf<Long?>(null) }
    var isPlaybackActive by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        val sessionToken = SessionToken(
            context,
            ComponentName(context, LumenPlaybackService::class.java),
        )
        val controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture.addListener(
            {
                runCatching { controllerFuture.get() }.onSuccess { controller ->
                    mediaController = controller
                }
            },
            ContextCompat.getMainExecutor(context),
        )
        onDispose {
            mediaController = null
            MediaController.releaseFuture(controllerFuture)
        }
    }

    DisposableEffect(mediaController) {
        val controller = mediaController ?: return@DisposableEffect onDispose {}
        isPlaybackActive = controller.isPlaying

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                isPlaybackActive = isPlaying
            }

            override fun onMediaItemTransition(mediaItem: ExoMediaItem?, reason: Int) {
                val idx = controller.currentMediaItemIndex
                if (idx >= 0) {
                    viewModel.updateSessionIndex(idx)
                }
            }
        }
        controller.addListener(listener)
        onDispose {
            controller.removeListener(listener)
        }
    }

    LaunchedEffect(mediaController, uiState.playbackSession?.sessionId) {
        val controller = mediaController ?: return@LaunchedEffect
        val session = uiState.playbackSession
        if (session == null) {
            if (controller.mediaItemCount > 0) {
                controller.stop()
                controller.clearMediaItems()
            }
            preparedSessionId = null
            return@LaunchedEffect
        }

        if (preparedSessionId != session.sessionId) {
            preparedSessionId = session.sessionId
            val mediaItems = session.queue.map { buildExoMediaItem(it) }
            val startPos = if (session.initialPositionMs > 3_000L &&
                (session.currentItem.durationMs <= 0L || session.initialPositionMs < session.currentItem.durationMs - 3_000L)
            ) {
                session.initialPositionMs
            } else {
                0L
            }
            controller.setMediaItems(mediaItems, session.currentIndex, startPos)
            val useSavedSpeed = PlayerPrefs.rememberSpeed && session.currentItem is VideoItem
            controller.setPlaybackSpeed(if (useSavedSpeed) PlayerPrefs.speed else 1f)
            controller.prepare()
            controller.playWhenReady = true
        }
    }

    // Mirror queue edits into the player without interrupting what is playing.
    LaunchedEffect(mediaController, uiState.playbackSession?.queue) {
        val controller = mediaController ?: return@LaunchedEffect
        val session = uiState.playbackSession ?: return@LaunchedEffect
        if (preparedSessionId != session.sessionId) return@LaunchedEffect
        val wanted = session.queue.map { it.id.toString() }
        if (wanted == List(controller.mediaItemCount) { controller.getMediaItemAt(it).mediaId }) return@LaunchedEffect
        val at = wanted.indexOf(controller.currentMediaItem?.mediaId)
        if (at < 0) return@LaunchedEffect
        val current = controller.currentMediaItemIndex
        controller.removeMediaItems(current + 1, controller.mediaItemCount)
        controller.removeMediaItems(0, current)
        controller.addMediaItems(0, session.queue.take(at).map { buildExoMediaItem(it) })
        controller.addMediaItems(session.queue.drop(at + 1).map { buildExoMediaItem(it) })
    }

    val requiredPermissions = remember { requiredMediaPermissions() }

    val computeRationale = {
        activity != null && requiredPermissions.any { perm ->
            ActivityCompat.shouldShowRequestPermissionRationale(activity, perm)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.syncPermissions(
            shouldShowRationale = computeRationale(),
            fromUserPromptResult = true,
        )
    }

    LaunchedEffect(Unit) {
        viewModel.syncPermissions(shouldShowRationale = computeRationale())
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.syncPermissions(shouldShowRationale = computeRationale())
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        val controller = mediaController ?: return@LifecycleEventEffect
        val session = uiState.playbackSession ?: return@LifecycleEventEffect
        val currentItem = session.currentItem
        val pos = controller.currentPosition.coerceAtLeast(0L)
        val dur = controller.duration.takeIf { it > 0L } ?: currentItem.durationMs
        viewModel.savePlaybackPosition(currentItem.id, pos, dur)

        val allowBackground = uiState.backgroundAudioEnabled || currentItem is AudioItem
        if (!allowBackground && controller.isPlaying) {
            controller.pause()
        }
    }

    val openAppSettings = {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        )
        context.startActivity(intent)
    }

    val stopAndClosePlayer: () -> Unit = {
        val controller = mediaController
        val session = uiState.playbackSession
        if (controller != null && session != null) {
            val pos = controller.currentPosition.coerceAtLeast(0L)
            val dur = controller.duration.takeIf { it > 0L } ?: session.currentItem.durationMs
            viewModel.savePlaybackPosition(session.currentItem.id, pos, dur)
            controller.stop()
            controller.clearMediaItems()
        }
        preparedSessionId = null
        viewModel.closePlayer()
    }

    val videosGridState = rememberLazyGridState()
    val musicGridState = rememberLazyGridState()
    val musicListState = rememberLazyListState()
    val foldersGridState = rememberLazyGridState()
    val folderDetailListState = rememberLazyListState()
    val scrollStates = remember(
        videosGridState,
        musicGridState,
        musicListState,
        foldersGridState,
        folderDetailListState,
    ) {
        LibraryScrollStates(
            videosGridState = videosGridState,
            musicGridState = musicGridState,
            musicListState = musicListState,
            foldersGridState = foldersGridState,
            folderDetailListState = folderDetailListState,
        )
    }

    val fullScreenSession = if (uiState.isPlayerFullScreen) uiState.playbackSession else null
    val miniPlayerSession = if (!uiState.isPlayerFullScreen) uiState.playbackSession else null

    // A video without background audio does not follow you to the Music tab.
    LaunchedEffect(uiState.activeTab, miniPlayerSession?.currentItem) {
        if (uiState.activeTab == LibraryTab.MUSIC && miniPlayerSession?.currentItem is VideoItem &&
            !uiState.backgroundAudioEnabled
        ) {
            stopAndClosePlayer()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        SharedTransitionLayout(
            modifier = Modifier
                .fillMaxSize()
                .then(if (showSortSheet) Modifier.blur(18.dp) else Modifier),
        ) {
            AnimatedContent(
                targetState = fullScreenSession,
                contentKey = { it != null },
                transitionSpec = {
                    fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                },
                label = "library_player_shared_transition",
                modifier = Modifier.fillMaxSize(),
            ) { activeSession ->
                CompositionLocalProvider(
                    LocalSharedTransitionScope provides this@SharedTransitionLayout,
                    LocalAnimatedVisibilityScope provides this@AnimatedContent,
                ) {
                    if (activeSession != null) {
                        LumenPlayerOverlay(
                            session = activeSession,
                            player = mediaController,
                            isTablet = isTablet,
                            backgroundAudioEnabled = uiState.backgroundAudioEnabled,
                            onToggleBackgroundAudio = { viewModel.toggleBackgroundAudio() },
                            onMinimize = { viewModel.minimizePlayer() },
                            onUpdateSessionIndex = { idx -> viewModel.updateSessionIndex(idx) },
                            onLoadSavedPosition = { mediaId -> viewModel.getSavedPosition(mediaId) },
                            onSavePlaybackPosition = { mediaId, posMs, durMs ->
                                viewModel.savePlaybackPosition(mediaId, posMs, durMs)
                            },
                            onClearPlaybackPosition = { mediaId ->
                                viewModel.clearPlaybackPosition(mediaId)
                            },
                            onClose = stopAndClosePlayer,
                        )
                    } else {
                        when (uiState.permissionStatus) {
                            PermissionStatus.CHECKING -> {
                                Box(modifier = Modifier.fillMaxSize())
                            }

                            PermissionStatus.DENIED_CAN_ASK,
                            PermissionStatus.DENIED_PERMANENTLY,
                            -> {
                                PermissionGateScreen(
                                    permissionStatus = uiState.permissionStatus,
                                    onRequestPermission = { permissionLauncher.launch(requiredPermissions) },
                                    onOpenSettings = openAppSettings,
                                    modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
                                )
                            }

                            PermissionStatus.GRANTED,
                            PermissionStatus.PARTIAL,
                            -> {
                                val miniBarContent: @Composable () -> Unit = {
                                    AnimatedVisibility(
                                        visible = miniPlayerSession != null,
                                        enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
                                        exit = slideOutVertically { it } + fadeOut(),
                                    ) {
                                        miniPlayerSession?.let { bgSession ->
                                            BackgroundMiniPlayerBar(
                                                session = bgSession,
                                                isPlaying = isPlaybackActive,
                                                hasNext = mediaController?.hasNextMediaItem() == true,
                                                onOpenFullScreen = {
                                                    haptics.tick()
                                                    viewModel.expandPlayer()
                                                },
                                                onTogglePlayPause = {
                                                    haptics.click()
                                                    mediaController?.let { c ->
                                                        if (c.isPlaying) c.pause() else c.play()
                                                    }
                                                },
                                                onNext = {
                                                    haptics.tick()
                                                    mediaController?.seekToNextMediaItem()
                                                },
                                                onStopAndClose = {
                                                    haptics.tick()
                                                    stopAndClosePlayer()
                                                },
                                                modifier = if (isTablet) {
                                                    Modifier
                                                        .padding(horizontal = 24.dp, vertical = 10.dp)
                                                        .widthIn(max = 720.dp)
                                                } else {
                                                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                                },
                                            )
                                        }
                                    }
                                }

                                if (isTablet) {
                                    TabletAdaptiveShell(
                                        uiState = uiState,
                                        isExpandedTwoPane = isExpandedTwoPane,
                                        scrollStates = scrollStates,
                                        onSelectTab = { tab ->
                                            haptics.tick()
                                            viewModel.selectTab(tab)
                                        },
                                        onRequestFullPermissions = { permissionLauncher.launch(requiredPermissions) },
                                        onOpenSortSheet = { showSortSheet = true },
                                        miniPlayerBar = miniBarContent,
                                        onOpenSettings = {
                                            haptics.tick()
                                            settingsPage = SettingsPage.ROOT
                                        },
                                        viewModel = viewModel,
                                    )
                                } else {
                                    PhoneAdaptiveShell(
                                        uiState = uiState,
                                        scrollStates = scrollStates,
                                        onSelectTab = { tab ->
                                            haptics.tick()
                                            viewModel.selectTab(tab)
                                        },
                                        onRequestFullPermissions = { permissionLauncher.launch(requiredPermissions) },
                                        onOpenSortSheet = { showSortSheet = true },
                                        miniPlayerBar = miniBarContent,
                                        onOpenSettings = {
                                            haptics.tick()
                                            settingsPage = SettingsPage.ROOT
                                        },
                                        viewModel = viewModel,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        PlaylistUi(uiState.videos + uiState.audios, uiState.playbackSession, viewModel)

        if (showSortSheet) {
            SortBottomSheet(
                currentField = uiState.sortField,
                currentOrder = uiState.sortOrder,
                onSelectField = { field -> viewModel.updateSortField(field) },
                onSelectOrder = { order -> viewModel.setSortOrder(order) },
                onDismiss = { showSortSheet = false },
            )
        }

        val shownPage = if (fullScreenSession == null) settingsPage else null
        var lastPage by remember { mutableStateOf(SettingsPage.ROOT) }
        val screen = androidx.compose.ui.platform.LocalConfiguration.current
        val twoPane = screen.screenWidthDp >= 840 && screen.screenHeightDp >= 480
        if (shownPage != null) lastPage = shownPage
        AnimatedVisibility(
            visible = shownPage != null,
            enter = slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it },
            exit = slideOutHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it },
        ) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                AnimatedContent(
                    targetState = lastPage,
                    transitionSpec = {
                        val dir = if (settingsDepth(targetState) > settingsDepth(initialState)) 1 else -1
                        (slideInHorizontally(tween(220, delayMillis = 90)) { dir * it / 8 } +
                            fadeIn(tween(180, delayMillis = 90))) togetherWith fadeOut(tween(90))
                    },
                    label = "settings_transition",
                    // Two panes: keep the screen still; only the detail pane animates.
                    contentKey = { if (twoPane) SettingsPage.ROOT else it },
                ) { page ->
                    SettingsScreen(
                        page = page,
                        onNavigate = { settingsPage = it },
                        onRescan = { viewModel.rescanLibrary() },
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = !splashDismissed && fullScreenSession == null,
            enter = fadeIn(tween(0)),
            exit = if (animationsEnabled) fadeOut(tween(durationMillis = 300)) else fadeOut(tween(0)),
        ) {
            LumenSplashOverlay(animationsEnabled, onPlayed = { splashPlayed = true })
        }
    }
}

@Composable
private fun BackgroundMiniPlayerBar(
    session: PlaybackSession,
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

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .lumenGlass()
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
            MediaThumbnail(
                item = item,
                shape = RoundedCornerShape(20.dp),
                targetSizePx = 160,
                fallbackIconSize = 22.dp,
                modifier = Modifier.size(46.dp),
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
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
                    shape = RoundedCornerShape(20.dp),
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

@Composable
private fun PhoneAdaptiveShell(
    uiState: LumenUiState,
    scrollStates: LibraryScrollStates,
    onSelectTab: (LibraryTab) -> Unit,
    onRequestFullPermissions: () -> Unit,
    onOpenSortSheet: () -> Unit,
    miniPlayerBar: @Composable () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: LumenViewModel,
) {
    val hazeState = rememberHazeState()
    CompositionLocalProvider(LocalHazeState provides hazeState) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.statusBars,
        bottomBar = {
            Column {
                miniPlayerBar()
                NavigationBar(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    tonalElevation = 0.dp,
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .lumenGlass()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
                        .testTag("phone_bottom_nav"),
                ) {
                    LibraryTab.entries.forEach { tab ->
                        val selected = tab == uiState.activeTab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { onSelectTab(tab) },
                            icon = {
                                Icon(
                                    imageVector = tabIcon(tab, selected),
                                    contentDescription = stringResource(tabLabelRes(tab)),
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(tabLabelRes(tab)),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                indicatorColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                        )
                    }
                    NavigationBarItem(
                        selected = false,
                        onClick = { ItemActions.showPlaylists = true },
                        icon = { Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Playlists") },
                        label = { Text("Lists", style = MaterialTheme.typography.labelLarge) },
                    )
                    NavigationBarItem(
                        selected = false,
                        onClick = onOpenSettings,
                        icon = { Icon(Ph.GearSix, contentDescription = "Settings") },
                        label = { Text("Settings", style = MaterialTheme.typography.labelLarge) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            indicatorColor = MaterialTheme.colorScheme.primary,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        modifier = Modifier.testTag("settings_button"),
                    )
                }
            }
        },
    ) { innerPadding ->
        CompositionLocalProvider(LocalBottomBarInset provides innerPadding.calculateBottomPadding()) {
        LibraryMainBody(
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

@Composable
private fun TabletAdaptiveShell(
    uiState: LumenUiState,
    isExpandedTwoPane: Boolean,
    scrollStates: LibraryScrollStates,
    onSelectTab: (LibraryTab) -> Unit,
    onRequestFullPermissions: () -> Unit,
    onOpenSortSheet: () -> Unit,
    miniPlayerBar: @Composable () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: LumenViewModel,
) {
    val hazeState = rememberHazeState()
    // Height of the mini player plus the system bar, so lists can scroll behind both.
    var bottomInsetPx by remember { mutableStateOf(0) }
    val bottomInset = with(LocalDensity.current) { bottomInsetPx.toDp() }
    CompositionLocalProvider(
        LocalHazeState provides hazeState,
        // No Surface here, so text colour has to be set or it defaults to black.
        LocalContentColor provides MaterialTheme.colorScheme.onBackground,
    ) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)),
    ) {
        // Large tablets get a full-height sidebar; smaller ones keep the compact rail.
        val config = LocalConfiguration.current
        val sidebar = config.screenWidthDp >= 840 && config.screenHeightDp >= 480
        val navItems: @Composable () -> Unit = {
            LibraryTab.entries.forEach { tab ->
                val selected = tab == uiState.activeTab
                NavEntry(sidebar, tabIcon(tab, selected), stringResource(tabLabelRes(tab)), selected,
                    "rail_tab_${tab.name.lowercase()}") { onSelectTab(tab) }
            }
            NavEntry(sidebar, Icons.AutoMirrored.Filled.QueueMusic, "Lists", false, "playlists_button") {
                ItemActions.showPlaylists = true
            }
        }
        if (sidebar) {
            Column(
                modifier = Modifier
                    .width(220.dp)
                    .fillMaxHeight()
                    .navigationBarsPadding()
                    .padding(12.dp),
            ) {
            LumenEmblem(
                modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 20.dp),
                height = 56.dp,
                contentDescription = stringResource(R.string.cd_lumen_logo),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(12.dp)
                    .testTag("tablet_nav_rail"),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                navItems()
                Spacer(Modifier.weight(1f))
                NavEntry(true, Ph.GearSix, "Settings", false, "settings_button", onOpenSettings)
            }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // The logo only shows when the screen is tall enough for it and all the tabs.
                if (config.screenHeightDp >= 520) {
                    LumenEmblem(
                        modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
                        height = 52.dp,
                        contentDescription = stringResource(R.string.cd_lumen_logo),
                    )
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier
                        .width(84.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 14.dp)
                        .testTag("tablet_nav_rail"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    navItems()
                    NavEntry(false, Ph.GearSix, "Settings", false, "settings_button", onOpenSettings)
                }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            CompositionLocalProvider(LocalBottomBarInset provides bottomInset) {
                LibraryMainBody(
                    uiState = uiState,
                    isTablet = true,
                    isExpandedTwoPane = isExpandedTwoPane,
                    scrollStates = scrollStates,
                    onRequestFullPermissions = onRequestFullPermissions,
                    onOpenSortSheet = onOpenSortSheet,
                    viewModel = viewModel,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { bottomInsetPx = it.height }
                    .navigationBarsPadding(),
            ) {
                miniPlayerBar()
            }
        }
    }
    }
}

/** One navigation destination: a full-width row in the sidebar, a stacked pill in the rail. */
@Composable
private fun NavEntry(
    wide: Boolean,
    icon: ImageVector,
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    if (!wide) {
        RailPill(icon, label, selected, tag, onClick)
        return
    }
    val content = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = content)
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, color = content)
    }
}

@Composable
private fun RailPill(icon: ImageVector, label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(72.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(width = 56.dp, height = 30.dp)
                .clip(RoundedCornerShape(50))
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun LibraryMainBody(
    uiState: LumenUiState,
    isTablet: Boolean,
    isExpandedTwoPane: Boolean,
    scrollStates: LibraryScrollStates,
    onRequestFullPermissions: () -> Unit,
    onOpenSortSheet: () -> Unit,
    viewModel: LumenViewModel,
    modifier: Modifier = Modifier,
) {
    val summaryLabel = remember(
        uiState.activeTab,
        uiState.videos.size,
        uiState.audios.size,
        uiState.folders.size,
        uiState.selectedFolder,
        uiState.selectedFolderItems.size,
        isExpandedTwoPane,
    ) {
        when (uiState.activeTab) {
            LibraryTab.VIDEOS -> "${uiState.videos.size} ${if (uiState.videos.size == 1) "video" else "videos"}"
            LibraryTab.MUSIC -> "${uiState.audios.size} ${if (uiState.audios.size == 1) "track" else "tracks"}"
            LibraryTab.FOLDERS -> {
                if (!isExpandedTwoPane && uiState.selectedFolder != null) {
                    "${uiState.selectedFolderItems.size} items in folder"
                } else {
                    "${uiState.folders.size} ${if (uiState.folders.size == 1) "folder" else "folders"}"
                }
            }
        }
    }

    Column(modifier = modifier) {
        LibraryTopHeader(
            activeTab = uiState.activeTab,
            selectedFolder = uiState.selectedFolder,
            isTwoPaneTablet = isExpandedTwoPane,
            itemSummaryLabel = if (uiState.isInitialLoading) "" else summaryLabel,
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
        )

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
                            listState = scrollStates.musicListState,
                            onPlayAudio = { track, queue -> viewModel.playMedia(track, queue, "music") },
                            onEmptyAction = emptyAction,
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

private fun settingsDepth(page: SettingsPage?): Int = when (page) {
    null -> 0
    SettingsPage.ROOT -> 1
    SettingsPage.ACCENT -> 3
    else -> 2
}

private fun tabIcon(tab: LibraryTab, selected: Boolean): ImageVector = when (tab) {
    LibraryTab.VIDEOS -> if (selected) Ph.FilmStripFill else Ph.FilmStrip
    LibraryTab.MUSIC -> if (selected) Ph.MusicNoteFill else Ph.MusicNote
    LibraryTab.FOLDERS -> if (selected) Ph.FolderFill else Ph.Folder
}

private fun tabLabelRes(tab: LibraryTab): Int = when (tab) {
    LibraryTab.VIDEOS -> R.string.tab_videos
    LibraryTab.MUSIC -> R.string.tab_music
    LibraryTab.FOLDERS -> R.string.tab_folders
}

private fun requiredMediaPermissions(): Array<String> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        arrayOf(
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        )
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO,
        )
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}
