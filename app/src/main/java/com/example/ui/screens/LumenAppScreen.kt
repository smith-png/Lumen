package com.example.ui.screens

import com.example.model.LibraryTab
import com.example.ui.components.LocalHeaderInset
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.AnimatedContentTransitionScope
import com.example.ui.components.MenuLock
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.mutableIntStateOf
import androidx.activity.compose.BackHandler
import com.example.ui.components.AppMenu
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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.windowsizeclass.WindowHeightSizeClass
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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
import com.example.data.PlayerPrefs
import com.example.model.AudioItem
import com.example.model.PermissionStatus
import com.example.model.VideoItem
import com.example.playback.LumenPlaybackService
import com.example.ui.components.LocalAnimatedVisibilityScope
import com.example.ui.components.LocalSharedTransitionScope
import com.example.ui.components.PermissionGateScreen
import com.example.ui.components.PlaylistUi
import com.example.ui.components.SortBottomSheet
import com.example.ui.components.areSystemAnimationsEnabled
import com.example.ui.components.rememberFold
import com.example.ui.components.rememberLumenHaptics
import com.example.ui.components.splitsColumns
import com.example.ui.player.FloatingMiniPlayer
import com.example.ui.player.LumenPlayerOverlay
import com.example.ui.player.buildExoMediaItem
import com.example.viewmodel.LumenViewModel
import kotlinx.coroutines.delay

internal class LibraryScrollStates(
    val videosGridState: LazyGridState,
    val musicGridState: LazyGridState,
    val foldersGridState: LazyGridState,
    val folderDetailListState: LazyGridState,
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

    val onboarding = remember { context.getSharedPreferences("lumen_onboarding", android.content.Context.MODE_PRIVATE) }
    var onboarded by remember {
        mutableStateOf(
            onboarding.getBoolean("done", false) || Build.VERSION.SDK_INT < 30 ||
                android.os.Environment.isExternalStorageManager(),
        )
    }
    val finishOnboarding = {
        onboarding.edit().putBoolean("done", true).apply()
        onboarded = true
    }
    var showSortSheet by remember { mutableStateOf(false) }
    var settingsPage by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    // A file, widget or running playback goes straight to its page.
    val external = remember {
        val intent = activity?.intent
        intent?.action == android.content.Intent.ACTION_VIEW &&
            intent.flags and android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0
    }
    val defaultModule = remember { HomeStore.defaultModule(context) }
    var showHome by rememberSaveable {
        mutableStateOf(defaultModule != HomeModule.MEDIA && !external && !com.example.playback.PlayerTools.isPlaying)
    }
    var modulePage by rememberSaveable { mutableStateOf<HomeModule?>(null) }
    var timerMode by rememberSaveable { mutableIntStateOf(0) }
    var resumePlayer by rememberSaveable { mutableStateOf(false) } // a page was opened over a video
    var defaultOpened by rememberSaveable { mutableStateOf(external) }
    val openModule: (HomeModule) -> Unit = { module ->
        // Other modules sit over the page you came from, so Back returns there.
        resumePlayer = false
        if (module == HomeModule.MEDIA) {
            showHome = false
            modulePage = null
        } else {
            timerMode = 0
            modulePage = module
        }
    }
    LaunchedEffect(HomeRoute.module, HomeRoute.settings, HomeRoute.home) {
        HomeRoute.module?.let {
            defaultOpened = true
            val overPlayer = uiState.isPlayerFullScreen && uiState.playbackSession != null
            openModule(it)
            timerMode = HomeRoute.timerMode
            HomeRoute.timerMode = 0
            if (overPlayer) {
                viewModel.minimizePlayer()
                resumePlayer = true
            }
            HomeRoute.module = null
        }
        HomeRoute.settings?.let {
            defaultOpened = true
            if (modulePage == null) showHome = false
            settingsPage = it
            HomeRoute.settings = null
        }
        if (HomeRoute.home) {
            defaultOpened = true
            showHome = true
            modulePage = null
            HomeRoute.home = false
        }
    }
    // Saveable, so the splash plays on a fresh launch and not when the activity is recreated.
    var splashDismissed by rememberSaveable { mutableStateOf(!HomeStore.splash(context)) }
    var splashPlayed by remember { mutableStateOf(false) }
    val animationsEnabled = remember(context) { areSystemAnimationsEnabled(context) }

    LaunchedEffect(uiState.permissionStatus, splashPlayed) {
        if (splashPlayed && uiState.permissionStatus != PermissionStatus.CHECKING) {
            splashDismissed = true
        }
    }

    var mediaController by remember { mutableStateOf<MediaController?>(null) }
    // A page opened over a video pauses it until you come back.
    LaunchedEffect(resumePlayer) { if (resumePlayer) mediaController?.pause() }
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
            com.example.together.Together.leave()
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
    val foldersGridState = rememberLazyGridState()
    val folderDetailListState = rememberLazyGridState()
    val scrollStates = remember(
        videosGridState,
        musicGridState,
        foldersGridState,
        folderDetailListState,
    ) {
        LibraryScrollStates(
            videosGridState = videosGridState,
            musicGridState = musicGridState,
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
                        LaunchedEffect(Unit) {
                            showHome = false
                            modulePage = null
                        }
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
                                    onContinue = { finishOnboarding() },
                                    modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
                                )
                            }

                            PermissionStatus.GRANTED,
                            PermissionStatus.PARTIAL,
                            -> {
                                if (!onboarded) {
                                    PermissionGateScreen(
                                        permissionStatus = uiState.permissionStatus,
                                        onRequestPermission = { permissionLauncher.launch(requiredPermissions) },
                                        onOpenSettings = openAppSettings,
                                        onContinue = { finishOnboarding() },
                                        modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
                                    )
                                } else {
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

                                val closeModule: () -> Unit = {
                                    modulePage = null
                                    if (resumePlayer) {
                                        resumePlayer = false
                                        viewModel.expandPlayer()
                                    }
                                }
                                BackHandler(modulePage != null, closeModule)
                                                                // What is on screen: the welcome page, the library (MEDIA) or a module.
                                val place: HomeModule? = modulePage ?: if (showHome) null else HomeModule.MEDIA
                                val goHome: () -> Unit = { modulePage = null; showHome = true }
                                val openSettings: (SettingsPage) -> Unit = { page ->
                                    haptics.tick()
                                    settingsPage = page
                                }
                                val selectTab: (LibraryTab) -> Unit = { tab ->
                                    haptics.tick()
                                    viewModel.selectTab(tab)
                                }
                                val pageMotion: AnimatedContentTransitionScope<HomeModule?>.() -> ContentTransform = {
                                    val dir = if (targetState == HomeModule.MEDIA || targetState == null) -1 else 1
                                    (slideInHorizontally(tween(280)) { dir * it / 8 } + fadeIn(tween(280))) togetherWith
                                        (slideOutHorizontally(tween(280)) { -dir * it / 16 } + fadeOut(tween(160)))
                                }
                                val homePage: @Composable () -> Unit = {
                                    HomeScreen(
                                        onModule = { module ->
                                            haptics.tick()
                                            openModule(module)
                                        },
                                        onResumeVideo = { uri, id ->
                                            showHome = false
                                            viewModel.openExternal(uri, "video/*", id)
                                        },
                                        onResumeTimer = { mode ->
                                            timerMode = mode
                                            modulePage = HomeModule.TIMERS
                                        },
                                        bottomBar = miniBarContent,
                                    )
                                }
                                val modulePageContent: @Composable (HomeModule) -> Unit = { open ->
                                    ModuleHost(open, timerMode, miniPlayerSession != null, miniBarContent, closeModule)
                                }
                                if (isTablet) {
                                    // The rail sits outside the page animation, so only the page moves.
                                    AnimatedContent(
                                        targetState = place,
                                        contentKey = { it != null },
                                        transitionSpec = pageMotion,
                                        label = "home_page",
                                    ) { shown ->
                                        if (shown == null) {
                                            homePage()
                                        } else {
                                            // While this whole frame is leaving, it keeps its last page.
                                            val inFrame = place ?: shown
                                            AppMenu(
                                                current = inFrame,
                                                onModule = openModule,
                                                onHome = goHome,
                                                onOpenSettings = openSettings,
                                            ) {
                                                TabletRailFrame(
                                                    bare = MenuLock.locked,
                                                    current = inFrame,
                                                    activeTab = uiState.activeTab,
                                                    onSelectTab = selectTab,
                                                    onModule = openModule,
                                                    onHome = goHome,
                                                    onOpenSettings = openSettings,
                                                ) {
                                                    AnimatedContent(
                                                        targetState = inFrame,
                                                        transitionSpec = {
                                                            val dir = if (targetState == HomeModule.MEDIA) -1 else 1
                                                            (slideInHorizontally(tween(280)) { dir * it / 8 } + fadeIn(tween(280))) togetherWith
                                                                (slideOutHorizontally(tween(280)) { -dir * it / 16 } + fadeOut(tween(160)))
                                                        },
                                                        label = "module_page",
                                                    ) { open ->
                                                        if (open == HomeModule.MEDIA) {
                                                            CompositionLocalProvider(LocalHeaderInset provides PaddingValues(0.dp)) {
                                                                TabletAdaptiveShell(
                                                                    uiState = uiState,
                                                                    isExpandedTwoPane = isExpandedTwoPane,
                                                                    scrollStates = scrollStates,
                                                                    onRequestFullPermissions = { permissionLauncher.launch(requiredPermissions) },
                                                                    onOpenSortSheet = { showSortSheet = true },
                                                                    miniPlayerBar = miniBarContent,
                                                                    viewModel = viewModel,
                                                                )
                                                            }
                                                        } else {
                                                            modulePageContent(open)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    AnimatedContent(targetState = place, transitionSpec = pageMotion, label = "page") { open ->
                                        if (open == null) {
                                            homePage()
                                        } else {
                                            AppMenu(
                                                current = open,
                                                onModule = openModule,
                                                onHome = goHome,
                                                onOpenSettings = openSettings,
                                            ) {
                                                if (open == HomeModule.MEDIA) {
                                                    PhoneAdaptiveShell(
                                                        uiState = uiState,
                                                        scrollStates = scrollStates,
                                                        onSelectTab = selectTab,
                                                        onRequestFullPermissions = { permissionLauncher.launch(requiredPermissions) },
                                                        onOpenSortSheet = { showSortSheet = true },
                                                        miniPlayerBar = miniBarContent,
                                                        onOpenSettings = openSettings,
                                                        viewModel = viewModel,
                                                    )
                                                } else {
                                                    modulePageContent(open)
                                                }
                                            }
                                        }
                                    }
                                }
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

        SideEffect {
            com.example.wellbeing.Wellbeing.mainArea = when {
                fullScreenSession != null -> "media"
                settingsPage != null -> "other"
                modulePage == HomeModule.GAMES -> "games"
                modulePage == HomeModule.TIMERS -> "timers"
                modulePage != null || showHome -> "other"
                else -> "media"
            }
        }

        LaunchedEffect(splashDismissed, onboarded) {
            if (splashDismissed && onboarded && !defaultOpened) {
                defaultOpened = true
                defaultModule?.takeIf { it != HomeModule.MEDIA }?.let(openModule)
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

private fun settingsDepth(page: SettingsPage?): Int = when (page) {
    null -> 0
    SettingsPage.ROOT -> 1
    else -> 2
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
