package com.example.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.shadow
import com.example.ui.components.PlaylistsTabContent
import com.example.ui.components.PlaylistTab
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.systemBars
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.graphics.graphicsLayer
import com.example.ui.player.FloatingMiniPlayer
import com.example.ui.player.MiniVideo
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

    // The full player saves progress itself; this covers playback in the mini player.
    LaunchedEffect(mediaController, miniPlayerSession?.currentItem, isPlaybackActive) {
        val controller = mediaController ?: return@LaunchedEffect
        val item = miniPlayerSession?.currentItem ?: return@LaunchedEffect
        do {
            val pos = controller.currentPosition
            if (controller.currentMediaItem?.mediaId == item.id.toString() && pos >= 3_000L) {
                val dur = controller.duration.takeIf { it > 0L } ?: item.durationMs
                viewModel.savePlaybackPosition(item.id, pos, dur)
            }
            delay(2_000L)
        } while (isPlaybackActive)
    }

    val togglePlayPause: () -> Unit = {
        haptics.click()
        mediaController?.let { c ->
            if (c.isPlaying) {
                c.pause()
            } else {
                if (c.playbackState == Player.STATE_ENDED) c.seekTo(0L)
                c.play()
            }
        }
    }

    // Blur the library behind the sort sheet.
    val libraryBlur by animateDpAsState(
        targetValue = if (showSortSheet) 18.dp else 0.dp,
        label = "library_blur",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        SharedTransitionLayout(
            modifier = Modifier
                .fillMaxSize()
                .then(if (libraryBlur > 0.dp) Modifier.blur(libraryBlur) else Modifier),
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
                                        // Wide screens show video in the floating card instead.
                                        visible = miniPlayerSession != null &&
                                            !(isTablet && miniPlayerSession.currentItem is VideoItem),
                                        enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
                                        exit = slideOutVertically { it } + fadeOut(),
                                    ) {
                                        miniPlayerSession?.takeUnless { isTablet && it.currentItem is VideoItem }?.let { bgSession ->
                                            BackgroundMiniPlayerBar(
                                                session = bgSession,
                                                player = mediaController,
                                                isPlaying = isPlaybackActive,
                                                hasNext = mediaController?.hasNextMediaItem() == true,
                                                onOpenFullScreen = {
                                                    haptics.tick()
                                                    viewModel.expandPlayer()
                                                },
                                                onTogglePlayPause = togglePlayPause,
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
                                        onOpenSettings = { page ->
                                            haptics.tick()
                                            settingsPage = page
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
                                        onOpenSettings = { page ->
                                            haptics.tick()
                                            settingsPage = page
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

        val granted = uiState.permissionStatus == PermissionStatus.GRANTED ||
            uiState.permissionStatus == PermissionStatus.PARTIAL
        FloatingMiniPlayer(
            item = miniPlayerSession?.currentItem?.takeIf { isTablet && granted && it is VideoItem },
            player = mediaController,
            isPlaying = isPlaybackActive,
            onExpand = {
                haptics.tick()
                viewModel.expandPlayer()
            },
            onTogglePlayPause = togglePlayPause,
            onClose = {
                haptics.tick()
                stopAndClosePlayer()
            },
        )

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
            enter = fadeIn(tween(180)) + scaleIn(tween(220), initialScale = 0.96f),
            exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.96f),
        ) {
            // Tablet: a floating panel. Phone: a solid full page.
            val panelShape = RoundedCornerShape(if (isTablet) 28.dp else 0.dp)
            val page = MaterialTheme.colorScheme.background
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // Tapping outside the panel closes it.
                    .background(if (isTablet) MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f) else page)
                    .pointerInput(Unit) { detectTapGestures { settingsPage = null } }
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(if (isTablet) 32.dp else 0.dp),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    modifier = Modifier
                        .widthIn(max = 960.dp)
                        .fillMaxSize()
                        .clip(panelShape)
                        // Stays solid while pages cross-fade, so the library never shows through.
                        .background(page)
                        .border(
                            1.dp,
                            if (isTablet) MaterialTheme.colorScheme.outlineVariant else page,
                            panelShape,
                        )
                        // Taps on blank parts of the panel must not reach the backdrop, which closes it.
                        .pointerInput(Unit) { detectTapGestures() }
                        .testTag("settings_panel"),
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
                        onClose = { settingsPage = null },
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

@Composable
private fun PhoneAdaptiveShell(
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
            Column {
                miniPlayerBar()
                Row(
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(start = 20.dp, end = 20.dp, bottom = 8.dp)
                        .fillMaxWidth()
                        .height(60.dp)
                        .shadow(12.dp, CircleShape)
                        .clip(CircleShape)
                        .lumenGlass()
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .padding(horizontal = 6.dp)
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

@Composable
private fun TabletAdaptiveShell(
    uiState: LumenUiState,
    isExpandedTwoPane: Boolean,
    scrollStates: LibraryScrollStates,
    onSelectTab: (LibraryTab) -> Unit,
    onRequestFullPermissions: () -> Unit,
    onOpenSortSheet: () -> Unit,
    miniPlayerBar: @Composable () -> Unit,
    onOpenSettings: (SettingsPage) -> Unit,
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
    // The frame around the content panel sits one step away from the page colour.
    val frame = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) {
        MaterialTheme.colorScheme.surfaceContainerLowest
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val panelShape = RoundedCornerShape(24.dp)
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(frame)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(
                WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
            ),
    ) {
        val config = LocalConfiguration.current
        Column(
            modifier = Modifier
                .width(80.dp)
                .fillMaxHeight()
                .padding(vertical = 8.dp)
                .testTag("tablet_nav_rail"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // The logo only shows when the screen is tall enough for it and all the tabs.
            if (config.screenHeightDp >= 520) {
                LumenEmblem(
                    modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
                    height = 48.dp,
                    contentDescription = stringResource(R.string.cd_lumen_logo),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LibraryTab.entries.forEach { tab ->
                    val selected = tab == uiState.activeTab
                    RailPill(tabIcon(tab, selected), stringResource(tabLabelRes(tab)), selected,
                        "rail_tab_${tab.name.lowercase()}") { onSelectTab(tab) }
                }
            }
            SettingsPill(onOpenSettings)
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(top = 4.dp, end = 8.dp, bottom = 8.dp)
                .clip(panelShape)
                .background(MaterialTheme.colorScheme.background)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, panelShape),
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
}

/** One icon-only rail destination; the pill marks the selected one. */
@Composable
private fun RailPill(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    tag: String,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(width = 56.dp, height = 46.dp)
            .clip(RoundedCornerShape(50))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Transparent)
            .then(
                if (onLongClick == null) {
                    Modifier.selectable(selected = selected, role = Role.Tab, onClick = onClick)
                } else {
                    Modifier.combinedClickable(
                        role = Role.Button,
                        onLongClickLabel = "Phone info",
                        onLongClick = onLongClick,
                        onClick = onClick,
                    )
                },
            )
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

/** Settings button. Press and hold opens Phone info. */
@Composable
private fun SettingsPill(onOpenSettings: (SettingsPage) -> Unit) {
    val context = LocalContext.current
    RailPill(Icons.Outlined.Timer, "Pomodoro", false, "pomodoro_button") {
        context.startActivity(android.content.Intent(context, com.example.PomodoroActivity::class.java))
    }
    RailPill(
        Ph.GearSix, "Settings", false, "settings_button",
        onLongClick = {
            if (!openPhoneInfo(context)) onOpenSettings(SettingsPage.NETWORK)
        },
        onClick = { onOpenSettings(SettingsPage.ROOT) },
    )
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
    onHeaderSettings: (() -> Unit)? = null,
) {
    Column(modifier = modifier) {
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
    LibraryTab.PLAYLISTS -> Ph.Playlist
}

private fun tabLabelRes(tab: LibraryTab): Int = when (tab) {
    LibraryTab.VIDEOS -> R.string.tab_videos
    LibraryTab.MUSIC -> R.string.tab_music
    LibraryTab.FOLDERS -> R.string.tab_folders
    LibraryTab.PLAYLISTS -> R.string.tab_playlists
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
