@file:kotlin.OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.ui.player

import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.WindowInsets
import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import com.example.R
import com.example.data.MediaStoreScanner
import com.example.data.PlayerPrefs
import com.example.model.AudioItem
import com.example.model.VideoItem
import com.example.playback.PlayerTools
import com.example.playback.SyncDelays
import com.example.ui.components.MediaSharedElementKey
import com.example.ui.components.MediaThumbnail
import com.example.ui.components.PillAction
import com.example.ui.components.isTabletop
import com.example.ui.components.rememberFold
import com.example.ui.components.rememberLumenHaptics
import com.example.ui.icons.Ph
import com.example.ui.theme.LumenCharcoal
import com.example.ui.theme.LumenCream
import com.example.ui.theme.LumenTheme
import com.example.viewmodel.PlaybackSession
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class ActivePlayerSheet {
    NONE,
    SPEED,
    AUDIO_TRACKS,
    SUBTITLES,
}

@OptIn(UnstableApi::class)
@Composable
fun LumenPlayerOverlay(
    session: PlaybackSession,
    player: Player?,
    isTablet: Boolean,
    backgroundAudioEnabled: Boolean,
    onToggleBackgroundAudio: () -> Unit,
    onMinimize: () -> Unit,
    onUpdateSessionIndex: (Int) -> Unit,
    onLoadSavedPosition: suspend (Long) -> Long,
    onSavePlaybackPosition: (mediaId: Long, positionMs: Long, durationMs: Long) -> Unit,
    onClearPlaybackPosition: (mediaId: Long) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity
    val haptics = rememberLumenHaptics()
    val coroutineScope = rememberCoroutineScope()
    val systemController = remember(context, activity) {
        SystemMediaControllerHelper(context = context, activity = activity)
    }

    var activeIndex by remember(session.sessionId, session.queue) {
        mutableIntStateOf(session.currentIndex)
    }
    var isPlaying by remember(player) { mutableStateOf(player?.isPlaying == true) }
    var durationMs by remember(session.sessionId) {
        mutableLongStateOf(
            player?.duration?.takeIf { it > 0L } ?: session.currentItem.durationMs.coerceAtLeast(0L),
        )
    }
    var positionMs by remember(session.sessionId) {
        mutableLongStateOf(
            player?.currentPosition?.coerceAtLeast(0L) ?: session.initialPositionMs.coerceAtLeast(0L),
        )
    }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }

    var controlsVisible by remember { mutableStateOf(true) }
    var isControlsLocked by remember { mutableStateOf(false) }
    var lockedHintTick by remember { mutableIntStateOf(0) }
    var showLockedHint by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var optionsOpen by remember { mutableStateOf(false) }
    var aspectMode by remember {
        mutableStateOf(
            VideoAspectMode.entries.firstOrNull { it.name == PlayerPrefs.aspect } ?: VideoAspectMode.FIT,
        )
    }
    var playbackSpeed by remember(player) {
        mutableFloatStateOf(player?.playbackParameters?.speed ?: 1.0f)
    }
    var activeSheet by remember { mutableStateOf(ActivePlayerSheet.NONE) }
    var isLandscapeLocked by remember { mutableStateOf(PlayerPrefs.landscapeLock) }

    var currentTracks by remember(player) { mutableStateOf(player?.currentTracks ?: Tracks.EMPTY) }
    var subtitlesDisabled by remember(player) {
        mutableStateOf(
            player?.trackSelectionParameters?.disabledTrackTypes?.contains(C.TRACK_TYPE_TEXT) == true,
        )
    }
    var externalSubtitles by remember(session.sessionId) {
        mutableStateOf<Map<Long, ExternalSubtitleConfig>>(emptyMap())
    }
    var activeCues by remember { mutableStateOf<List<Cue>>(emptyList()) }

    var syncMode by remember { mutableStateOf<SyncMode?>(null) }
    var syncDelayMs by remember { mutableLongStateOf(0L) }
    var subtitleReloadTick by remember { mutableIntStateOf(0) }
    var subtitleAppliedMs by remember { mutableLongStateOf(0L) }

    var errorInfo by remember { mutableStateOf<PlayerErrorInfo?>(null) }
    var statusBannerText by remember { mutableStateOf<String?>(null) }
    var resumedFromMs by remember(session.sessionId) {
        val currentPlayerPos = player?.currentPosition ?: 0L
        mutableLongStateOf(
            if (currentPlayerPos < 1_000L && session.initialPositionMs > 3_000L) {
                session.initialPositionMs
            } else {
                0L
            },
        )
    }

    // Gesture state
    var stageSize by remember { mutableStateOf(IntSize.Zero) }
    var activeGestureKind by remember { mutableStateOf(PlayerGestureKind.NONE) }
    var gestureFraction by remember { mutableFloatStateOf(0.5f) }
    var gestureReleaseNonce by remember { mutableIntStateOf(0) }
    var isGestureDragging by remember { mutableStateOf(false) }
    var lastHapticStep by remember { mutableIntStateOf(-1) }
    var lastHapticEdge by remember { mutableIntStateOf(0) } // -1 min, +1 max, 0 middle
    var doubleTapDirection by remember { mutableStateOf(DoubleTapSeekDirection.NONE) }
    var doubleTapNonce by remember { mutableIntStateOf(0) }
    var tapSeekStartMs by remember { mutableLongStateOf(0L) }
    var tapSeekMs by remember { mutableStateOf<Long?>(null) }
    var tapPlayNonce by remember { mutableIntStateOf(0) }
    var tapPlayPaused by remember { mutableStateOf(false) }

    var seekPreviewMs by remember { mutableStateOf<Long?>(null) }
    var seekStartMs by remember { mutableLongStateOf(0L) }
    var isHoldingSpeed by remember { mutableStateOf(false) }

    val currentMediaItem = session.queue.getOrElse(activeIndex) { session.currentItem }
    var zoom by remember(currentMediaItem.id) { mutableFloatStateOf(1f) }
    var panX by remember(currentMediaItem.id) { mutableFloatStateOf(0f) }
    var panY by remember(currentMediaItem.id) { mutableFloatStateOf(0f) }

    LaunchedEffect(currentMediaItem is VideoItem) {
        if (currentMediaItem is VideoItem && PlayerPrefs.landscapeLock) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    val handleClose: () -> Unit = {
        val currentId = currentMediaItem.id
        val pos = player?.currentPosition?.coerceAtLeast(0L) ?: positionMs
        val dur = player?.duration?.takeIf { it > 0L } ?: currentMediaItem.durationMs
        onSavePlaybackPosition(currentId, pos, dur)
        systemController.resetBrightnessOverride()
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onClose()
    }

    val handleMinimize: () -> Unit = {
        val currentId = currentMediaItem.id
        val pos = player?.currentPosition?.coerceAtLeast(0L) ?: positionMs
        val dur = player?.duration?.takeIf { it > 0L } ?: currentMediaItem.durationMs
        onSavePlaybackPosition(currentId, pos, dur)
        systemController.resetBrightnessOverride()
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onMinimize()
    }

    val latestMinimize by rememberUpdatedState(handleMinimize)

    // Picture-in-picture: mark the video as eligible, and show only the picture while in it.
    var inPip by remember { mutableStateOf(false) }
    DisposableEffect(currentMediaItem.id) {
        val video = currentMediaItem as? VideoItem
        PlayerTools.videoSize = video?.let { it.width to it.height }
        onDispose { PlayerTools.videoSize = null }
    }
    DisposableEffect(context) {
        val host = context as? ComponentActivity
        val listener = Consumer<PictureInPictureModeChangedInfo> { inPip = it.isInPictureInPictureMode }
        host?.addOnPictureInPictureModeChangedListener(listener)
        onDispose { host?.removeOnPictureInPictureModeChangedListener(listener) }
    }
    LaunchedEffect(inPip, controlsVisible) {
        if (inPip) {
            controlsVisible = false
            activeSheet = ActivePlayerSheet.NONE
        }
    }

    BackHandler {
        when {
            isControlsLocked -> {
                isControlsLocked = false
                controlsVisible = true
                showLockedHint = false
                haptics.tick()
            }
            currentMediaItem is VideoItem || backgroundAudioEnabled -> {
                haptics.tick()
                handleMinimize()
            }
            else -> handleClose()
        }
    }

    BackHandler(enabled = syncMode != null) { syncMode = null }

    val openSyncPanel: (SyncMode) -> Unit = { mode ->
        SyncDelays.load(context, currentMediaItem.id.toString())
        syncDelayMs = if (mode == SyncMode.SUBTITLE) {
            SyncDelays.subtitleUs / 1_000L
        } else {
            SyncDelays.audioUs / 1_000L
        }
        subtitleAppliedMs = SyncDelays.subtitleUs / 1_000L
        subtitleReloadTick = 0
        activeSheet = ActivePlayerSheet.NONE
        controlsVisible = false
        syncMode = mode
    }

    LaunchedEffect(currentMediaItem.id) { syncMode = null }

    // A saved audio delay is easy to forget, so say when a file has one.
    LaunchedEffect(currentMediaItem.id) {
        SyncDelays.load(context, currentMediaItem.id.toString())
        val audioMs = SyncDelays.audioUs / 1_000L
        if (audioMs != 0L) {
            val signed = if (audioMs > 0L) "+$audioMs" else "−${-audioMs}"
            statusBannerText = context.getString(R.string.player_audio_delay_active, signed)
        }
    }

    // A later subtitle delay needs lines that have already gone by, so after the last
    // tap, step back far enough for the player to read them again.
    LaunchedEffect(subtitleReloadTick) {
        if (subtitleReloadTick == 0) return@LaunchedEffect
        delay(800L)
        val target = SyncDelays.subtitleUs / 1_000L
        if (target > subtitleAppliedMs) {
            player?.let {
                it.seekTo((it.currentPosition - target.coerceAtLeast(0L) - 500L).coerceAtLeast(0L))
            }
        }
        subtitleAppliedMs = target
    }

    // Reset brightness override when leaving the full-screen player
    DisposableEffect(systemController) {
        onDispose {
            systemController.resetBrightnessOverride()
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Keep the screen awake while a video is playing; pause or leave and it can sleep again.
    val keepAwake = isPlaying && currentMediaItem is VideoItem
    DisposableEffect(view, keepAwake) {
        view.keepScreenOn = keepAwake
        onDispose { view.keepScreenOn = false }
    }

    // Immersive video: system bars stay hidden; a swipe from the edge shows them briefly.
    DisposableEffect(view, activity, currentMediaItem, errorInfo, activeSheet) {
        val window = activity?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, view) else null
        if (controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (currentMediaItem is VideoItem && errorInfo == null) {
                controller.isAppearanceLightStatusBars = false // white icons over video
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {}
    }

    // Bring the bars back only when the player itself closes.
    DisposableEffect(view, activity) {
        onDispose {
            activity?.window?.let {
                WindowCompat.getInsetsController(it, view).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Observe active MediaController / Player without releasing it (owned by LumenPlaybackService)
    DisposableEffect(player, session.sessionId, session.queue) {
        if (player == null) {
            return@DisposableEffect onDispose {}
        }

        isPlaying = player.isPlaying
        currentTracks = player.currentTracks
        subtitlesDisabled = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
        playbackSpeed = player.playbackParameters.speed
        val initialIdx = player.currentMediaItemIndex
        if (initialIdx in session.queue.indices &&
            player.currentMediaItem?.mediaId == session.queue[initialIdx].id.toString()
        ) {
            activeIndex = initialIdx
        }

        // Saves under whatever the player holds now. Once playback is cleared it holds
        // nothing, so closing cannot overwrite the saved position with zero.
        fun saveProgress() {
            val playingId = player.currentMediaItem?.mediaId ?: return
            val item = session.queue.firstOrNull { it.id.toString() == playingId } ?: return
            val pos = player.currentPosition.coerceAtLeast(0L)
            val dur = player.duration.takeIf { it > 0L } ?: item.durationMs
            onSavePlaybackPosition(item.id, pos, dur)
        }

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing) saveProgress()
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                if (!isScrubbing) positionMs = newPosition.positionMs.coerceAtLeast(0L)
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                if (!isHoldingSpeed) playbackSpeed = playbackParameters.speed
            }

            override fun onTracksChanged(tracks: Tracks) {
                currentTracks = tracks
                subtitlesDisabled = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
            }

            override fun onCues(cueGroup: CueGroup) {
                // Keep the whole cue: it carries where on screen the line belongs.
                activeCues = cueGroup.cues.filter { !it.text.isNullOrBlank() }
            }

            override fun onMediaItemTransition(mediaItem: ExoMediaItem?, reason: Int) {
                val previousItem = session.queue.getOrNull(activeIndex)
                if (previousItem != null && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    onClearPlaybackPosition(previousItem.id)
                }

                val newIndex = player.currentMediaItemIndex
                if (newIndex in session.queue.indices) {
                    activeIndex = newIndex
                    onUpdateSessionIndex(newIndex)
                    val newItem = session.queue[newIndex]
                    activeCues = emptyList()
                    errorInfo = null
                    durationMs = newItem.durationMs.coerceAtLeast(0L)

                    if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
                        coroutineScope.launch {
                            val saved = if (PlayerPrefs.resumePlayback) onLoadSavedPosition(newItem.id) else 0L
                            if (saved > 3_000L && (newItem.durationMs <= 0L || saved < newItem.durationMs - 3_000L)) {
                                player.seekTo(saved)
                                positionMs = saved
                                resumedFromMs = saved
                            } else {
                                resumedFromMs = 0L
                            }
                        }
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    val d = player.duration
                    if (d > 0L) durationMs = d
                    errorInfo = null
                } else if (playbackState == Player.STATE_ENDED) {
                    onClearPlaybackPosition(currentMediaItem.id)
                    controlsVisible = true
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                controlsVisible = true
                errorInfo = mapPlaybackException(
                    error = error,
                    mimeType = currentMediaItem.mimeType,
                    unsupportedTitle = context.getString(R.string.player_error_unsupported_title),
                    unsupportedBodyTemplate = context.getString(R.string.player_error_unsupported_body),
                    missingTitle = context.getString(R.string.player_error_missing_title),
                    missingBody = context.getString(R.string.player_error_missing_body),
                    genericMessage = context.getString(R.string.player_error_generic),
                )
            }
        }

        player.addListener(listener)
        onDispose {
            saveProgress()
            player.removeListener(listener)
        }
    }

    // Poll progress & periodically persist resume position
    LaunchedEffect(player, isPlaying, isScrubbing, currentMediaItem.id) {
        if (player == null) return@LaunchedEffect
        var saveCounter = 0
        while (true) {
            if (!isScrubbing) {
                val pos = player.currentPosition.coerceAtLeast(0L)
                positionMs = pos
                val d = player.duration
                if (d > 0L) durationMs = d

                if (isPlaying && ++saveCounter >= 8) {
                    saveCounter = 0
                    onSavePlaybackPosition(currentMediaItem.id, pos, durationMs)
                }
            }
            // Paused, nothing moves; seeks are reported by the listener.
            delay(if (isPlaying) 250L else 1_000L)
        }
    }

    // Auto-hide controls after 3.5 seconds during video playback
    LaunchedEffect(
        controlsVisible,
        isPlaying,
        isScrubbing,
        activeSheet,
        interactionTick,
        currentMediaItem,
        isControlsLocked,
        optionsOpen,
    ) {
        if (currentMediaItem is VideoItem &&
            controlsVisible &&
            isPlaying &&
            !isScrubbing &&
            !isControlsLocked &&
            !optionsOpen &&
            activeSheet == ActivePlayerSheet.NONE &&
            errorInfo == null
        ) {
            delay(3_500L)
            controlsVisible = false
        }
    }

    // Auto-dismiss gesture HUD after drag ends
    LaunchedEffect(gestureReleaseNonce, isGestureDragging) {
        if (gestureReleaseNonce > 0 && !isGestureDragging) {
            delay(750L)
            activeGestureKind = PlayerGestureKind.NONE
        }
    }

    // Ends a run of double-tap seeks
    LaunchedEffect(doubleTapNonce) {
        if (doubleTapNonce > 0) {
            delay(900L)
            doubleTapDirection = DoubleTapSeekDirection.NONE
            tapSeekMs = null
        }
    }

    // Auto-dismiss locked controls hint
    LaunchedEffect(lockedHintTick) {
        if (lockedHintTick > 0) {
            showLockedHint = true
            delay(2_400L)
            showLockedHint = false
        }
    }

    // Auto-dismiss transient resume/status banners
    LaunchedEffect(resumedFromMs) {
        if (resumedFromMs > 0L) {
            delay(4_500L)
            resumedFromMs = 0L
        }
    }

    LaunchedEffect(statusBannerText) {
        if (statusBannerText != null) {
            delay(3_200L)
            statusBannerText = null
        }
    }

    fun applySubtitle(uri: android.net.Uri, name: String, mime: String) {
        val activePlayer = player ?: return
        val updatedMap = externalSubtitles + (currentMediaItem.id to ExternalSubtitleConfig(uri = uri, label = name, mimeType = mime))
        externalSubtitles = updatedMap
        val resumePos = activePlayer.currentPosition.coerceAtLeast(0L)
        val wasPlaying = activePlayer.playWhenReady
        activePlayer.trackSelectionParameters = activePlayer.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .build()
        subtitlesDisabled = false
        activePlayer.setMediaItems(session.queue.map { buildExoMediaItem(it, updatedMap[it.id]) }, activeIndex, resumePos)
        activePlayer.prepare()
        activePlayer.playWhenReady = wasPlaying
    }

    // Reapply a subtitle downloaded earlier for this video
    LaunchedEffect(player, currentMediaItem.id) {
        val saved = savedSubtitle(context, currentMediaItem.id)
        if (saved != null && currentMediaItem.id !in externalSubtitles) {
            applySubtitle(android.net.Uri.fromFile(saved), saved.name, subtitleMime(saved.name))
        }
    }

    var searchingSubtitles by remember { mutableStateOf(false) }
    if (searchingSubtitles) {
        SubtitleWebSearch(
            title = currentMediaItem.title,
            mediaId = currentMediaItem.id,
            onDownloaded = { file ->
                searchingSubtitles = false
                applySubtitle(android.net.Uri.fromFile(file), file.name, subtitleMime(file.name))
            },
            onDismiss = { searchingSubtitles = false },
        )
    }

    // System file picker for external .srt subtitles
    val srtPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val activePlayer = player ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }

        val fileName = resolveDisplayName(context, uri) ?: "subtitles.srt"
        val lower = fileName.lowercase()
        val mime = when {
            lower.endsWith(".srt") -> MimeTypes.APPLICATION_SUBRIP
            lower.endsWith(".vtt") -> MimeTypes.TEXT_VTT
            lower.endsWith(".ass") || lower.endsWith(".ssa") -> MimeTypes.TEXT_SSA
            else -> null
        }

        if (mime == null) {
            statusBannerText = context.getString(R.string.player_srt_invalid)
            return@rememberLauncherForActivityResult
        }

        applySubtitle(uri, fileName, mime)
        activeSheet = ActivePlayerSheet.NONE
        statusBannerText = context.getString(R.string.player_srt_loaded, fileName)
    }

    val sharedKey = MediaSharedElementKey(
        mediaId = currentMediaItem.id,
        isVideo = currentMediaItem is VideoItem,
        source = session.sharedSource,
    )

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("lumen_player_overlay"),
        // Black behind video, so nothing light shows when the keyboard brings the status bar back.
        color = if (currentMediaItem is VideoItem) androidx.compose.ui.graphics.Color.Black else MaterialTheme.colorScheme.background,
    ) {
        val isAppDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val video = currentMediaItem is VideoItem
        Box(modifier = Modifier.fillMaxSize()) {
            if (optionsOpen && !inPip) {
                val screen = if (!video) null else ScreenOptions(
                    fitLabel = context.getString(aspectMode.labelRes),
                    fitChanged = aspectMode != VideoAspectMode.FIT,
                    rotationLocked = isLandscapeLocked,
                    audioOnly = backgroundAudioEnabled,
                    onFit = {
                            haptics.tick()
                            interactionTick++
                            aspectMode = aspectMode.next()
                            PlayerPrefs.updateAspect(aspectMode.name)
                            zoom = 1f
                            panX = 0f
                            panY = 0f
                            statusBannerText = context.getString(aspectMode.labelRes)
                    },
                    onRotate = {
                            haptics.tick()
                            interactionTick++
                            isLandscapeLocked = !isLandscapeLocked
                            PlayerPrefs.updateLandscapeLock(isLandscapeLocked)
                            activity?.requestedOrientation = if (isLandscapeLocked) {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            }
                    },
                    onAudioOnly = {
                            haptics.click()
                            interactionTick++
                            val nextEnabled = !backgroundAudioEnabled
                            onToggleBackgroundAudio()
                            statusBannerText = context.getString(
                                if (nextEnabled) {
                                    R.string.player_background_audio_on
                                } else {
                                    R.string.player_background_audio_off
                                },
                            )
                    },
                )
                Box(Modifier.fillMaxSize().zIndex(10f)) {
                    LumenTheme(darkTheme = video || isAppDark, forceDark = video) {
                        PlayerOptionsPanel(screen, onDismiss = { optionsOpen = false })
                    }
                }
            }

            if (!inPip) com.example.together.WatchTogether(player, visible = video && controlsVisible)
            val together = com.example.together.Together
            // Brings up the controls, where the host notice lights up.
            LaunchedEffect(together.blockedTick) {
                if (android.os.SystemClock.elapsedRealtime() - together.blockedAt < 1000) {
                    controlsVisible = true
                    interactionTick++
                }
            }
            val screenSize = androidx.compose.ui.platform.LocalConfiguration.current
            val roomInset by androidx.compose.animation.core.animateDpAsState(
                if (together.panel && video && !inPip && screenSize.screenWidthDp > screenSize.screenHeightDp) {
                    com.example.together.panelWidth(screenSize.screenWidthDp)
                } else 0.dp,
                label = "room_inset",
            )

            when (currentMediaItem) {
                is VideoItem -> LumenTheme(darkTheme = true, forceDark = true) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(end = roomInset)
                            .onSizeChanged { stageSize = it }
                            .pointerInput(isControlsLocked, errorInfo, player) {
                                detectTapGestures(
                                    onPress = {
                                        try {
                                            tryAwaitRelease()
                                        } finally {
                                            if (isHoldingSpeed) {
                                                player?.setPlaybackSpeed(playbackSpeed)
                                                isHoldingSpeed = false
                                            }
                                        }
                                    },
                                    onLongPress = {
                                        if (PlayerPrefs.holdForSpeed && !isControlsLocked && !com.example.together.Together.locked &&
                                            errorInfo == null && player?.isPlaying == true
                                        ) {
                                            isHoldingSpeed = true
                                            player.setPlaybackSpeed(PlayerPrefs.holdSpeed)
                                            haptics.click()
                                        }
                                    },
                                    onTap = {
                                        if (errorInfo != null) return@detectTapGestures
                                        if (isControlsLocked) {
                                            haptics.tick()
                                            lockedHintTick++
                                        } else {
                                            controlsVisible = !controlsVisible
                                            interactionTick++
                                        }
                                    },
                                    onDoubleTap = { offset ->
                                        if (isControlsLocked || errorInfo != null || player == null) {
                                            return@detectTapGestures
                                        }
                                        if (com.example.together.Together.blocked()) return@detectTapGestures
                                        // Middle third plays or pauses; the sides still seek.
                                        val third = stageSize.width / 3f
                                        if (offset.x >= third && offset.x <= third * 2f) {
                                            haptics.click()
                                            tapPlayPaused = player.isPlaying
                                            tapPlayNonce++
                                            if (player.isPlaying) player.pause() else player.play()
                                            interactionTick++
                                            return@detectTapGestures
                                        }
                                        val isLeft = offset.x < stageSize.width / 2f
                                        val direction = if (isLeft) {
                                            DoubleTapSeekDirection.BACKWARD
                                        } else {
                                            DoubleTapSeekDirection.FORWARD
                                        }
                                        // Taps in the same direction add up.
                                        val base = tapSeekMs ?: player.currentPosition.coerceAtLeast(0L)
                                        if (tapSeekMs == null || direction != doubleTapDirection) tapSeekStartMs = base
                                        val step = PlayerPrefs.seekStep * 1000L
                                        val limit = durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                                        val targetPos = (if (isLeft) base - step else base + step).coerceIn(0L, limit)
                                        player.seekTo(targetPos)
                                        positionMs = targetPos
                                        tapSeekMs = targetPos
                                        haptics.tick()
                                        doubleTapDirection = direction
                                        doubleTapNonce++
                                        interactionTick++
                                    },
                                )
                            }
                            // One detector for all one-finger swipes: each swipe locks to one axis.
                            .pointerInput(isControlsLocked, errorInfo, player, session.sessionId) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    // Leave the screen edges to Android's own system-bar swipes.
                                    val edge = 48.dp.toPx()
                                    if (isControlsLocked || errorInfo != null ||
                                        down.position.y < edge || down.position.y > size.height - edge
                                    ) {
                                        return@awaitEachGesture
                                    }
                                    var overSlop = Offset.Zero
                                    val first = awaitTouchSlopOrCancellation(down.id) { change, over ->
                                        change.consume()
                                        overSlop = over
                                    } ?: return@awaitEachGesture
                                    if (isHoldingSpeed) return@awaitEachGesture

                                    if (PlayerPrefs.swipeSeek && player != null && abs(overSlop.x) > abs(overSlop.y)) {
                                        if (com.example.together.Together.blocked()) return@awaitEachGesture
                                        var dragPx = overSlop.x
                                        var finished = false
                                        seekStartMs = player.currentPosition.coerceAtLeast(0L)
                                        fun preview() {
                                            val target = swipeSeekTarget(seekStartMs, dragPx, size.width, durationMs)
                                            seekPreviewMs = target
                                            player.seekTo(target)
                                        }
                                        com.example.together.Together.scrubbing = true
                                        com.example.playback.LumenPlaybackService.scrub(true)
                                        try {
                                            preview()
                                            finished = drag(first.id) { change ->
                                                dragPx += change.positionChange().x
                                                change.consume()
                                                preview()
                                            }
                                        } finally {
                                            val end = if (finished) seekPreviewMs ?: seekStartMs else seekStartMs
                                            player.seekTo(end)
                                            positionMs = end
                                            seekPreviewMs = null
                                            com.example.playback.LumenPlaybackService.scrub(false)
                                            com.example.together.Together.scrubbing = false
                                            com.example.together.Together.room?.commit()
                                        }
                                        return@awaitEachGesture
                                    }

                                    // Swipe down in the middle third shrinks to the mini player.
                                    if (overSlop.y > abs(overSlop.x) &&
                                        down.position.x > size.width / 3f &&
                                        down.position.x < size.width * 2f / 3f
                                    ) {
                                        var dragY = overSlop.y
                                        val finished = drag(first.id) { change ->
                                            dragY += change.positionChange().y
                                            change.consume()
                                        }
                                        if (finished && dragY > 96.dp.toPx()) {
                                            haptics.tick()
                                            latestMinimize()
                                        }
                                        return@awaitEachGesture
                                    }

                                    if (!PlayerPrefs.swipeBrightnessVolume) return@awaitEachGesture
                                    isGestureDragging = true
                                    activeGestureKind = if (down.position.x < size.width / 2f) {
                                        gestureFraction = systemController.readCurrentBrightnessFraction()
                                        lastHapticStep = (gestureFraction * 12f).roundToInt()
                                        PlayerGestureKind.BRIGHTNESS
                                    } else {
                                        gestureFraction = systemController.readCurrentVolumeFraction()
                                        lastHapticStep = -1
                                        PlayerGestureKind.VOLUME
                                    }
                                    lastHapticEdge = 0

                                    fun applyDrag(dragAmount: Float) {
                                        val dragSpanPx = (size.height * 0.65f).coerceAtLeast(240f)
                                        val nextFraction = (gestureFraction - (dragAmount / dragSpanPx)).coerceIn(0f, 1f)
                                        gestureFraction = nextFraction

                                        when (activeGestureKind) {
                                            PlayerGestureKind.BRIGHTNESS -> {
                                                systemController.applyBrightnessFraction(nextFraction)
                                                val step = (nextFraction * 12f).roundToInt()
                                                if (step != lastHapticStep) {
                                                    lastHapticStep = step
                                                    haptics.tick()
                                                }
                                                val edge = when {
                                                    nextFraction <= 0.02f -> -1
                                                    nextFraction >= 0.98f -> 1
                                                    else -> 0
                                                }
                                                if (edge != 0 && edge != lastHapticEdge) {
                                                    haptics.click()
                                                }
                                                lastHapticEdge = edge
                                            }
                                            PlayerGestureKind.VOLUME -> {
                                                val step = systemController.applyVolumeFraction(nextFraction)
                                                if (step != lastHapticStep) {
                                                    lastHapticStep = step
                                                    haptics.tick()
                                                }
                                                val edge = when {
                                                    nextFraction <= 0.01f -> -1
                                                    nextFraction >= 0.99f -> 1
                                                    else -> 0
                                                }
                                                if (edge != 0 && edge != lastHapticEdge) {
                                                    haptics.click()
                                                }
                                                lastHapticEdge = edge
                                            }
                                            PlayerGestureKind.NONE -> Unit
                                        }
                                    }

                                    try {
                                        applyDrag(overSlop.y)
                                        drag(first.id) { change ->
                                            applyDrag(change.positionChange().y)
                                            change.consume()
                                        }
                                    } finally {
                                        isGestureDragging = false
                                        gestureReleaseNonce++
                                    }
                                }
                            }
                            // Two fingers. Last in the chain, so it sees events first and the
                            // one-finger gestures above stand down.
                            .pointerInput(isControlsLocked, errorInfo, currentMediaItem.id) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    do {
                                        val event = awaitPointerEvent()
                                        val fingers = event.changes.count { it.pressed }
                                        if (fingers >= 2 && PlayerPrefs.pinchZoom &&
                                            !isControlsLocked && errorInfo == null
                                        ) {
                                            zoom = nextZoom(zoom, event.calculateZoom())
                                            val pan = event.calculatePan()
                                            panX = clampPan(panX + pan.x, size.width, zoom)
                                            panY = clampPan(panY + pan.y, size.height, zoom)
                                            event.changes.forEach { it.consume() }
                                        }
                                    } while (event.changes.any { it.pressed })
                                    if (zoom < 1.05f) {
                                        zoom = 1f
                                        panX = 0f
                                        panY = 0f
                                    }
                                }
                            },
                    ) {
                        // Tabletop posture: picture above the hinge, controls in the lower half.
                        val fold = rememberFold()
                        // A portrait chat keeps the picture at the top, above the messages.
                        val dock = com.example.together.Together.dockPx
                        val tabletopInset = if (dock > 0) {
                            with(LocalDensity.current) { (stageSize.height - dock).coerceAtLeast(0).toDp() }
                        } else if (fold != null && fold.isTabletop) {
                            with(LocalDensity.current) {
                                (stageSize.height - fold.bounds.top).coerceAtLeast(0).toDp()
                            }
                        } else {
                            0.dp
                        }
                        VideoStageWithAspect(
                            player = player,
                            video = currentMediaItem,
                            aspectMode = aspectMode,
                            sharedKey = sharedKey,
                            zoom = zoom,
                            panX = panX,
                            panY = panY,
                            modifier = Modifier.fillMaxSize().padding(
                                top = if (dock > 0) with(LocalDensity.current) {
                                    WindowInsets.statusBarsIgnoringVisibility.getTop(this).toDp()
                                } else 0.dp,
                                bottom = tabletopInset,
                            ),
                        )

                        // Subtitles overlay (embedded + external .srt). The saved height applies,
                        // lifted above the controls while they are on screen.
                        val savedHeight = if (dock > 0) tabletopInset + 6.dp else with(LocalDensity.current) {
                            (stageSize.height * PlayerPrefs.subtitlePosition / 100f).toDp()
                        } + tabletopInset
                        val subtitleBottom by animateDpAsState(
                            targetValue = if (dock == 0 && controlsVisible && !isControlsLocked) {
                                maxOf(savedHeight, 196.dp)
                            } else {
                                savedHeight
                            },
                            label = "subtitle_bottom",
                        )
                        if (activeCues.isNotEmpty() && !subtitlesDisabled) {
                            val size = player?.videoSize
                            PositionedSubtitles(
                                cues = activeCues,
                                videoAspect = if (aspectMode == VideoAspectMode.FIT && size != null &&
                                    size.width > 0 && size.height > 0
                                ) {
                                    size.width * size.pixelWidthHeightRatio / size.height
                                } else {
                                    null
                                },
                                bottom = subtitleBottom,
                                controlsShown = controlsVisible && !isControlsLocked,
                                modifier = Modifier.padding(bottom = tabletopInset),
                            )
                        }

                        // Hold-for-speed and zoom feedback
                        PlayPauseBadge(tapPlayNonce, tapPlayPaused, Modifier.align(Alignment.Center))
                        val gestureLabel = when {
                            isHoldingSpeed -> "${PlayerPrefs.holdSpeed}× speed"
                            zoom > 1f -> "Zoom ${(zoom * 100).roundToInt()}%"
                            else -> null
                        }
                        if (gestureLabel != null) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = LumenCharcoal.copy(alpha = 0.86f),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 116.dp),
                            ) {
                                Text(
                                    text = gestureLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = LumenCream,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                )
                            }
                        }

                        // Gesture HUD capsules (Brightness on left, Volume on right)
                        // Keep the last real state so the fade-out stays on its own side
                        var lastHudKind by remember { mutableStateOf(PlayerGestureKind.BRIGHTNESS) }
                        if (activeGestureKind != PlayerGestureKind.NONE) lastHudKind = activeGestureKind
                        VerticalGestureCapsuleHud(
                            kind = lastHudKind,
                            visible = activeGestureKind != PlayerGestureKind.NONE,
                            fraction = gestureFraction,
                            modifier = Modifier
                                .align(
                                    if (lastHudKind == PlayerGestureKind.BRIGHTNESS) {
                                        Alignment.CenterStart
                                    } else {
                                        Alignment.CenterEnd
                                    },
                                )
                                .padding(horizontal = 28.dp),
                        )

                        // Controls overlay. While swiping or double-tapping, only its seek bar shows.
                        val seekTarget = seekPreviewMs ?: tapSeekMs
                        var barOnly by remember { mutableStateOf(false) }
                        var seekChange by remember { mutableLongStateOf(0L) }
                        // Held through the fade-out, so hidden buttons never flash back.
                        if (controlsVisible || seekTarget != null) barOnly = seekTarget != null
                        if (seekTarget != null) {
                            seekChange = seekTarget - if (seekPreviewMs != null) seekStartMs else tapSeekStartMs
                        }
                        AnimatedVisibility(
                            visible = (controlsVisible || seekTarget != null) && !isControlsLocked && errorInfo == null,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .systemBarsPadding()
                                    .displayCutoutPadding(),
                            ) {
                                if (!barOnly) {
                                    PlayerTopBar(
                                        title = currentMediaItem.title,
                                        subtitle = buildString {
                                            append(currentMediaItem.bucketName)
                                            if (currentMediaItem.formattedResolution.isNotEmpty()) {
                                                append(" • ")
                                                append(currentMediaItem.formattedResolution)
                                            }
                                        },
                                        isVideo = true,
                                        roomCount = com.example.together.Together.room?.let { it.members.size + 1 } ?: 0,
                                        onTogether = if (com.example.together.Together.available) {
                                            { com.example.together.Together.panel = !com.example.together.Together.panel }
                                        } else null,
                                        playbackSpeed = playbackSpeed,
                                        subtitlesActive = !subtitlesDisabled && extractSelectableTracks(
                                            currentTracks,
                                            C.TRACK_TYPE_TEXT,
                                        ).any { it.isSelected },
                                        onMinimize = {
                                            haptics.tick()
                                            handleMinimize()
                                        },
                                        onLockControls = {
                                            haptics.click()
                                            isControlsLocked = true
                                            controlsVisible = false
                                            lockedHintTick++
                                        },
                                        onOpenOptions = { optionsOpen = true },
                                        onOpenSpeed = {
                                            haptics.tick()
                                            interactionTick++
                                            if (!com.example.together.Together.blocked()) activeSheet = ActivePlayerSheet.SPEED
                                        },
                                        onOpenAudioTracks = {
                                            haptics.tick()
                                            interactionTick++
                                            activeSheet = ActivePlayerSheet.AUDIO_TRACKS
                                        },
                                        onOpenSubtitles = {
                                            haptics.tick()
                                            interactionTick++
                                            activeSheet = ActivePlayerSheet.SUBTITLES
                                        },
                                        onClose = {
                                            haptics.tick()
                                            handleClose()
                                        },
                                        modifier = Modifier.align(Alignment.TopCenter),
                                    )
                                }

                                PlayerControlsFooter(
                                    isPlaying = isPlaying,
                                    isScrubbing = isScrubbing,
                                    positionMs = { seekPreviewMs ?: tapSeekMs ?: if (isScrubbing) scrubPositionMs else positionMs },
                                    barOnly = barOnly,
                                    seekChangeMs = seekChange,
                                    durationMs = durationMs.coerceAtLeast(1L),
                                    hasPrevious = player?.hasPreviousMediaItem() == true,
                                    hasNext = player?.hasNextMediaItem() == true,
                                    onSeekChanged = { value ->
                                        if (!com.example.together.Together.blocked()) {
                                            if (!isScrubbing) com.example.playback.LumenPlaybackService.scrub(true)
                                            com.example.together.Together.scrubbing = true
                                            isScrubbing = true
                                            scrubPositionMs = value.toLong()
                                            player?.seekTo(scrubPositionMs)
                                            interactionTick++
                                        }
                                    },
                                    onSeekFinished = {
                                        if (isScrubbing) {
                                            player?.seekTo(scrubPositionMs)
                                            positionMs = scrubPositionMs
                                            isScrubbing = false
                                            com.example.playback.LumenPlaybackService.scrub(false)
                                            com.example.together.Together.scrubbing = false
                                            com.example.together.Together.room?.commit()
                                            interactionTick++
                                        }
                                    },
                                    onPlayPause = {
                                        if (com.example.together.Together.blocked()) return@PlayerControlsFooter
                                        val activePlayer = player ?: return@PlayerControlsFooter
                                        haptics.click()
                                        interactionTick++
                                        if (activePlayer.isPlaying) activePlayer.pause() else activePlayer.play()
                                    },
                                    onPrevious = {
                                        if (com.example.together.Together.blocked()) return@PlayerControlsFooter
                                        haptics.tick()
                                        interactionTick++
                                        player?.seekToPreviousMediaItem()
                                    },
                                    onNext = {
                                        if (com.example.together.Together.blocked()) return@PlayerControlsFooter
                                        haptics.tick()
                                        interactionTick++
                                        player?.seekToNextMediaItem()
                                    },
                                    onReplay10 = {
                                        if (com.example.together.Together.blocked()) return@PlayerControlsFooter
                                        val activePlayer = player ?: return@PlayerControlsFooter
                                        haptics.tick()
                                        interactionTick++
                                        activePlayer.seekTo((activePlayer.currentPosition - (PlayerPrefs.seekStep * 1000L)).coerceAtLeast(0L))
                                    },
                                    onForward10 = {
                                        if (com.example.together.Together.blocked()) return@PlayerControlsFooter
                                        val activePlayer = player ?: return@PlayerControlsFooter
                                        haptics.tick()
                                        interactionTick++
                                        activePlayer.seekTo(activePlayer.currentPosition + (PlayerPrefs.seekStep * 1000L))
                                    },
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .widthIn(max = 760.dp),
                                )
                            }
                        }

                        // Subtitle / audio delay panel
                        syncMode?.let { mode ->
                            if (!isControlsLocked && errorInfo == null) {
                                SyncPanel(
                                    mode = mode,
                                    delayMs = syncDelayMs,
                                    currentPositionMs = { player?.currentPosition ?: 0L },
                                    onDelayChange = { requested ->
                                        haptics.tick()
                                        if (mode == SyncMode.SUBTITLE) {
                                            SyncDelays.setSubtitleMs(context, requested)
                                            syncDelayMs = SyncDelays.subtitleUs / 1_000L
                                            subtitleReloadTick++
                                        } else {
                                            SyncDelays.setAudioMs(context, requested)
                                            syncDelayMs = SyncDelays.audioUs / 1_000L
                                        }
                                    },
                                    onClose = { syncMode = null },
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .padding(horizontal = 16.dp),
                                )
                            }
                        }

                        // Unlock pill shown when user taps screen while locked
                        AnimatedVisibility(
                            visible = isControlsLocked && showLockedHint && errorInfo == null,
                            enter = fadeIn() + slideInVertically { it / 2 },
                            exit = fadeOut() + slideOutVertically { it / 2 },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .systemBarsPadding()
                                .padding(bottom = 32.dp),
                        ) {
                            Surface(
                                onClick = {
                                    haptics.click()
                                    isControlsLocked = false
                                    controlsVisible = true
                                    showLockedHint = false
                                    interactionTick++
                                },
                                shape = RoundedCornerShape(20.dp),
                                color = LumenCharcoal.copy(alpha = 0.90f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("player_unlock_controls_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Ph.LockOpen,
                                        contentDescription = stringResource(R.string.player_cd_unlock_controls),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.player_controls_locked),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = LumenCream,
                                    )
                                }
                            }
                        }
                    }
                }

                is AudioItem -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .systemBarsPadding(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PlayerTopBar(
                            title = stringResource(R.string.player_now_playing),
                            subtitle = currentMediaItem.album,
                            isVideo = false,
                            playbackSpeed = playbackSpeed,
                            subtitlesActive = false,
                            onMinimize = {
                                haptics.tick()
                                handleMinimize()
                            },
                            onLockControls = {},
                            onOpenOptions = { optionsOpen = true },
                            onOpenSpeed = {
                                haptics.tick()
                                activeSheet = ActivePlayerSheet.SPEED
                            },
                            onOpenAudioTracks = {},
                            onOpenSubtitles = {},
                            onClose = {
                                haptics.tick()
                                handleClose()
                            },
                        )

                        val artwork: @Composable (Modifier) -> Unit = { artSize ->
                        Surface(
                            modifier = Modifier
                                .then(artSize),
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            shadowElevation = 0.dp,
                        ) {
                            Box {
                                MediaThumbnail(
                                    item = currentMediaItem,
                                    shape = RoundedCornerShape(24.dp),
                                    targetSizePx = 640,
                                    fallbackIconSize = 64.dp,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                LyricsOverlay(currentMediaItem.displayName, Modifier.align(Alignment.BottomCenter))
                            }
                        }
                        }
                        val trackInfo: @Composable () -> Unit = {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 560.dp)
                                .padding(horizontal = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = currentMediaItem.title,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${currentMediaItem.artist} • ${currentMediaItem.album}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        }
                        val transport: @Composable () -> Unit = {
                        PlayerControlsFooter(
                            isPlaying = isPlaying,
                            isScrubbing = isScrubbing,
                            positionMs = { if (isScrubbing) scrubPositionMs else positionMs },
                            durationMs = durationMs.coerceAtLeast(1L),
                            hasPrevious = player?.hasPreviousMediaItem() == true,
                            hasNext = player?.hasNextMediaItem() == true,
                            onSeekChanged = { value ->
                                        if (!com.example.together.Together.blocked()) {
                                            if (!isScrubbing) com.example.playback.LumenPlaybackService.scrub(true)
                                            com.example.together.Together.scrubbing = true
                                            isScrubbing = true
                                            scrubPositionMs = value.toLong()
                                            player?.seekTo(scrubPositionMs)
                                            interactionTick++
                                        }
                                    },
                            onSeekFinished = {
                                        if (isScrubbing) {
                                            player?.seekTo(scrubPositionMs)
                                            positionMs = scrubPositionMs
                                            isScrubbing = false
                                            com.example.playback.LumenPlaybackService.scrub(false)
                                            com.example.together.Together.scrubbing = false
                                            com.example.together.Together.room?.commit()
                                            interactionTick++
                                        }
                                    },
                            onPlayPause = {
                                        if (com.example.together.Together.blocked()) return@PlayerControlsFooter
                                val activePlayer = player ?: return@PlayerControlsFooter
                                haptics.click()
                                if (activePlayer.isPlaying) activePlayer.pause() else activePlayer.play()
                            },
                            onPrevious = {
                                        if (com.example.together.Together.blocked()) return@PlayerControlsFooter
                                haptics.tick()
                                player?.seekToPreviousMediaItem()
                            },
                            onNext = {
                                        if (com.example.together.Together.blocked()) return@PlayerControlsFooter
                                haptics.tick()
                                player?.seekToNextMediaItem()
                            },
                            onReplay10 = {
                                        if (com.example.together.Together.blocked()) return@PlayerControlsFooter
                                val activePlayer = player ?: return@PlayerControlsFooter
                                haptics.tick()
                                activePlayer.seekTo((activePlayer.currentPosition - (PlayerPrefs.seekStep * 1000L)).coerceAtLeast(0L))
                            },
                            onForward10 = {
                                        if (com.example.together.Together.blocked()) return@PlayerControlsFooter
                                val activePlayer = player ?: return@PlayerControlsFooter
                                haptics.tick()
                                activePlayer.seekTo(activePlayer.currentPosition + (PlayerPrefs.seekStep * 1000L))
                            },
                            modifier = Modifier.widthIn(max = 640.dp),
                        )
                        }

                        if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                            Row(
                                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BoxWithConstraints(
                                    modifier = Modifier.weight(0.8f).fillMaxHeight().padding(8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    artwork(Modifier.size(minOf(maxWidth, maxHeight, 320.dp)))
                                }
                                Column(
                                    modifier = Modifier.weight(1.2f).verticalScroll(rememberScrollState()),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    trackInfo()
                                    transport()
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                            artwork(Modifier.size(if (isTablet) 320.dp else 260.dp))
                            Spacer(modifier = Modifier.height(28.dp))
                            trackInfo()
                            Spacer(modifier = Modifier.weight(1f))
                            transport()
                        }
                    }
                }
            }

            // Resume indicator pill with Start Over button
            AnimatedVisibility(
                visible = resumedFromMs > 0L && errorInfo == null && !isControlsLocked,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .systemBarsPadding()
                    .padding(top = 68.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.testTag("resume_indicator_pill"),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.player_resumed_from,
                                MediaStoreScanner.formatDuration(resumedFromMs),
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        PillAction(
                            stringResource(R.string.player_start_over),
                            {
                                haptics.tick()
                                player?.seekTo(0L)
                                positionMs = 0L
                                resumedFromMs = 0L
                                onClearPlaybackPosition(currentMediaItem.id)
                            },
                            Modifier.testTag("resume_start_over_button"),
                            icon = Ph.ArrowCounterClockwise,
                        )
                    }
                }
            }

            // Transient pill for aspect mode / background audio / loaded .srt feedback
            AnimatedVisibility(
                visible = statusBannerText != null && errorInfo == null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .systemBarsPadding()
                    .padding(top = 72.dp),
            ) {
                statusBannerText?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = LumenCharcoal.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.testTag("player_status_banner"),
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelLarge,
                            color = LumenCream,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        )
                    }
                }
            }

            // Unsupported format / unavailable file overlay
            errorInfo?.let { info ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LumenCharcoal.copy(alpha = 0.88f))
                        .systemBarsPadding(),
                    contentAlignment = Alignment.Center,
                ) {
                    UnsupportedFormatErrorCard(
                        errorInfo = info,
                        hasNext = player?.hasNextMediaItem() == true,
                        onNext = {
                            errorInfo = null
                            player?.seekToNextMediaItem()
                        },
                        onClose = handleClose,
                    )
                }
            }
        }
    }

    val sheetOverVideo = currentMediaItem is VideoItem
    LumenTheme(
        darkTheme = sheetOverVideo || MaterialTheme.colorScheme.background.luminance() < 0.5f,
        forceDark = sheetOverVideo,
    ) {
        when (activeSheet) {
            ActivePlayerSheet.SPEED -> {
                SpeedSelectorSheet(
                    currentSpeed = playbackSpeed,
                    onSelectSpeed = { newSpeed ->
                        playbackSpeed = newSpeed
                        player?.setPlaybackSpeed(newSpeed)
                        if (currentMediaItem is VideoItem) PlayerPrefs.updateSpeed(newSpeed)
                        interactionTick++
                    },
                    onDismiss = { activeSheet = ActivePlayerSheet.NONE },
                )
            }

            ActivePlayerSheet.AUDIO_TRACKS -> {
                val audioTracks = remember(currentTracks) {
                    extractSelectableTracks(currentTracks, C.TRACK_TYPE_AUDIO)
                }
                AudioTrackSelectorSheet(
                    audioTracks = audioTracks,
                    onSelectTrack = { track ->
                        val activePlayer = player ?: return@AudioTrackSelectorSheet
                        activePlayer.trackSelectionParameters = activePlayer.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                            .setOverrideForType(
                                TrackSelectionOverride(track.mediaTrackGroup, track.trackIndex),
                            )
                            .build()
                    },
                    delayMs = remember { SyncDelays.load(context, currentMediaItem.id.toString()); SyncDelays.audioUs / 1_000L },
                    onStepDelay = { by ->
                        haptics.tick()
                        SyncDelays.setAudioMs(context, SyncDelays.audioUs / 1_000L + by)
                        SyncDelays.audioUs / 1_000L
                    },
                    onOpenDelay = { openSyncPanel(SyncMode.AUDIO) },
                    onDismiss = { activeSheet = ActivePlayerSheet.NONE },
                )
            }

            ActivePlayerSheet.SUBTITLES -> {
                val extLabel = externalSubtitles[currentMediaItem.id]?.label
                val subtitleTracks = remember(currentTracks, extLabel) {
                    extractSelectableTracks(currentTracks, C.TRACK_TYPE_TEXT, externalSrtLabel = extLabel)
                }
                SubtitleSelectorSheet(
                    subtitleTracks = subtitleTracks,
                    subtitlesDisabled = subtitlesDisabled,
                    onDisableSubtitles = {
                        val activePlayer = player ?: return@SubtitleSelectorSheet
                        subtitlesDisabled = true
                        activeCues = emptyList()
                        activePlayer.trackSelectionParameters = activePlayer.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                            .build()
                    },
                    onSelectSubtitle = { track ->
                        val activePlayer = player ?: return@SubtitleSelectorSheet
                        subtitlesDisabled = false
                        activePlayer.trackSelectionParameters = activePlayer.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setOverrideForType(
                                TrackSelectionOverride(track.mediaTrackGroup, track.trackIndex),
                            )
                            .build()
                    },
                    onSearchOnline = {
                        activeSheet = ActivePlayerSheet.NONE
                        searchingSubtitles = true
                    },
                    onPickExternalSrt = {
                        srtPickerLauncher.launch(
                            arrayOf("application/x-subrip", "text/plain", "text/*", "*/*"),
                        )
                    },
                    delayMs = remember {
                        SyncDelays.load(context, currentMediaItem.id.toString())
                        subtitleAppliedMs = SyncDelays.subtitleUs / 1_000L
                        subtitleReloadTick = 0
                        subtitleAppliedMs
                    },
                    onStepDelay = { by ->
                        haptics.tick()
                        SyncDelays.setSubtitleMs(context, SyncDelays.subtitleUs / 1_000L + by)
                        subtitleReloadTick++
                        SyncDelays.subtitleUs / 1_000L
                    },
                    onOpenDelay = { openSyncPanel(SyncMode.SUBTITLE) },
                    onDismiss = { activeSheet = ActivePlayerSheet.NONE },
                )
            }

            ActivePlayerSheet.NONE -> Unit
        }
    }
}
