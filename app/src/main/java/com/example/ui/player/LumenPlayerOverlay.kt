package com.example.ui.player

import androidx.core.util.Consumer
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.activity.ComponentActivity
import com.example.playback.PlayerTools
import com.example.ui.components.isTabletop
import com.example.ui.components.rememberFold
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxHeight
import com.example.ui.icons.Ph
import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import com.example.R
import com.example.data.MediaStoreScanner
import com.example.data.PlayerPrefs
import com.example.model.AudioItem
import com.example.model.MediaItem
import com.example.model.VideoItem
import com.example.playback.SyncDelays
import com.example.ui.components.LumenMotion
import com.example.ui.components.MediaSharedElementKey
import com.example.ui.components.MediaThumbnail
import com.example.ui.components.lumenSharedThumbnailBounds
import com.example.ui.components.rememberLumenHaptics
import com.example.ui.theme.LumenCharcoal
import com.example.ui.theme.LumenCream
import com.example.ui.theme.LumenTheme
import com.example.viewmodel.PlaybackSession
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class ActivePlayerSheet {
    NONE,
    SPEED,
    AUDIO_TRACKS,
    SUBTITLES,
}

data class ExternalSubtitleConfig(
    val uri: Uri,
    val label: String,
    val mimeType: String,
)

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
    var hasRenderedFirstFrame by remember(session.sessionId, player) {
        val current = session.queue.getOrElse(activeIndex) { session.currentItem }
        mutableStateOf(current !is VideoItem || (player?.videoSize?.width ?: 0) > 0)
    }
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
    var activeCues by remember { mutableStateOf<List<String>>(emptyList()) }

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
            backgroundAudioEnabled -> {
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

    // Immersive video: system bars stay hidden; a swipe from the edge shows them briefly.
    DisposableEffect(view, activity, currentMediaItem, errorInfo, activeSheet) {
        val window = activity?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, view) else null
        if (controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (currentMediaItem is VideoItem && errorInfo == null) {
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
        if ((player.videoSize.width) > 0) {
            hasRenderedFirstFrame = true
        }

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val dur = player.duration.takeIf { it > 0L } ?: currentMediaItem.durationMs
                    onSavePlaybackPosition(currentMediaItem.id, pos, dur)
                }
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                if (!isHoldingSpeed) playbackSpeed = playbackParameters.speed
            }

            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
            }

            override fun onTracksChanged(tracks: Tracks) {
                currentTracks = tracks
                subtitlesDisabled = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
            }

            override fun onCues(cueGroup: CueGroup) {
                activeCues = cueGroup.cues.mapNotNull { cue ->
                    cue.text?.toString()?.takeIf { it.isNotBlank() }
                }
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
                    hasRenderedFirstFrame = newItem !is VideoItem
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
            val pos = player.currentPosition.coerceAtLeast(0L)
            val dur = player.duration.takeIf { it > 0L } ?: currentMediaItem.durationMs
            onSavePlaybackPosition(currentMediaItem.id, pos, dur)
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
            delay(250L)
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
    ) {
        if (currentMediaItem is VideoItem &&
            controlsVisible &&
            isPlaying &&
            !isScrubbing &&
            !isControlsLocked &&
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

    // Auto-dismiss double-tap seek feedback
    LaunchedEffect(doubleTapNonce) {
        if (doubleTapNonce > 0) {
            delay(700L)
            doubleTapDirection = DoubleTapSeekDirection.NONE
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

        val subtitleConfig = ExternalSubtitleConfig(
            uri = uri,
            label = fileName,
            mimeType = mime,
        )
        val updatedMap = externalSubtitles + (currentMediaItem.id to subtitleConfig)
        externalSubtitles = updatedMap

        val resumePos = activePlayer.currentPosition.coerceAtLeast(0L)
        val wasPlaying = activePlayer.playWhenReady
        val updatedQueue = session.queue.map { buildExoMediaItem(it, updatedMap[it.id]) }

        activePlayer.trackSelectionParameters = activePlayer.trackSelectionParameters
            .buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .build()
        subtitlesDisabled = false

        activePlayer.setMediaItems(updatedQueue, activeIndex, resumePos)
        activePlayer.prepare()
        activePlayer.playWhenReady = wasPlaying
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
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (currentMediaItem) {
                is VideoItem -> LumenTheme(darkTheme = true) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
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
                                        if (PlayerPrefs.holdForSpeed && !isControlsLocked &&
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
                                        val isLeft = offset.x < stageSize.width / 2f
                                        val targetPos = if (isLeft) {
                                            (player.currentPosition - (PlayerPrefs.seekStep * 1000L)).coerceAtLeast(0L)
                                        } else {
                                            val limit = durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                                            (player.currentPosition + (PlayerPrefs.seekStep * 1000L)).coerceAtMost(limit)
                                        }
                                        player.seekTo(targetPos)
                                        positionMs = targetPos
                                        haptics.tick()
                                        doubleTapDirection = if (isLeft) {
                                            DoubleTapSeekDirection.BACKWARD
                                        } else {
                                            DoubleTapSeekDirection.FORWARD
                                        }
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
                                        var dragPx = overSlop.x
                                        seekStartMs = player.currentPosition.coerceAtLeast(0L)
                                        seekPreviewMs = swipeSeekTarget(seekStartMs, dragPx, size.width, durationMs)
                                        val finished = drag(first.id) { change ->
                                            dragPx += change.positionChange().x
                                            change.consume()
                                            seekPreviewMs = swipeSeekTarget(seekStartMs, dragPx, size.width, durationMs)
                                        }
                                        if (finished) {
                                            seekPreviewMs?.let {
                                                player.seekTo(it)
                                                positionMs = it
                                            }
                                        }
                                        seekPreviewMs = null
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
                        val tabletopInset = if (fold != null && fold.isTabletop) {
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
                            hasRenderedFirstFrame = hasRenderedFirstFrame,
                            sharedKey = sharedKey,
                            zoom = zoom,
                            panX = panX,
                            panY = panY,
                            modifier = Modifier.fillMaxSize().padding(bottom = tabletopInset),
                        )

                        // Subtitles overlay (embedded + external .srt). The saved height applies,
                        // lifted above the controls while they are on screen.
                        val savedHeight = with(LocalDensity.current) {
                            (stageSize.height * PlayerPrefs.subtitlePosition / 100f).toDp()
                        } + tabletopInset
                        val subtitleBottom by animateDpAsState(
                            targetValue = if (controlsVisible && !isControlsLocked) {
                                maxOf(savedHeight, 196.dp)
                            } else {
                                savedHeight
                            },
                            label = "subtitle_bottom",
                        )
                        if (activeCues.isNotEmpty() && !subtitlesDisabled) {
                            SubtitleOverlayBox(
                                cues = activeCues,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(start = 24.dp, end = 24.dp, bottom = subtitleBottom),
                            )
                        }

                        // Swipe-to-seek, hold-for-speed and zoom feedback
                        val gestureLabel = seekPreviewMs?.let { target ->
                            val change = target - seekStartMs
                            val sign = if (change < 0L) "−" else "+"
                            MediaStoreScanner.formatDuration(target) + "  (" + sign +
                                MediaStoreScanner.formatDuration(kotlin.math.abs(change)) + ")"
                        } ?: when {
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
                        VerticalGestureCapsuleHud(
                            kind = activeGestureKind,
                            fraction = gestureFraction,
                            modifier = Modifier
                                .align(
                                    if (activeGestureKind == PlayerGestureKind.BRIGHTNESS) {
                                        Alignment.CenterStart
                                    } else {
                                        Alignment.CenterEnd
                                    },
                                )
                                .padding(horizontal = 28.dp),
                        )

                        // Double-tap ±10s feedback pill
                        DoubleTapSeekFeedback(
                            direction = doubleTapDirection,
                            modifier = Modifier
                                .align(
                                    if (doubleTapDirection == DoubleTapSeekDirection.BACKWARD) {
                                        Alignment.CenterStart
                                    } else {
                                        Alignment.CenterEnd
                                    },
                                )
                                .padding(horizontal = 42.dp),
                        )

                        // Controls overlay
                        AnimatedVisibility(
                            visible = controlsVisible && !isControlsLocked && errorInfo == null,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                LumenCharcoal.copy(alpha = 0.82f),
                                                LumenCharcoal.copy(alpha = 0.14f),
                                                LumenCharcoal.copy(alpha = 0.88f),
                                            ),
                                        ),
                                    )
                                    .systemBarsPadding()
                                    .displayCutoutPadding(),
                            ) {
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
                                    aspectMode = aspectMode,
                                    playbackSpeed = playbackSpeed,
                                    backgroundAudioEnabled = backgroundAudioEnabled,
                                    subtitlesActive = !subtitlesDisabled && extractSelectableTracks(
                                        currentTracks,
                                        C.TRACK_TYPE_TEXT,
                                    ).any { it.isSelected },
                                    onMinimize = {
                                        haptics.tick()
                                        handleMinimize()
                                    },
                                    onToggleBackgroundAudio = {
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
                                    onLockControls = {
                                        haptics.click()
                                        isControlsLocked = true
                                        controlsVisible = false
                                        lockedHintTick++
                                    },
                                    onRotateClick = {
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
                                    onCycleAspect = {
                                        haptics.tick()
                                        interactionTick++
                                        aspectMode = aspectMode.next()
                                        PlayerPrefs.updateAspect(aspectMode.name)
                                        zoom = 1f
                                        panX = 0f
                                        panY = 0f
                                        statusBannerText = context.getString(aspectMode.labelRes)
                                    },
                                    onOpenSpeed = {
                                        haptics.tick()
                                        interactionTick++
                                        activeSheet = ActivePlayerSheet.SPEED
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

                                PlayerControlsFooter(
                                    isPlaying = isPlaying,
                                    isScrubbing = isScrubbing,
                                    positionMs = if (isScrubbing) scrubPositionMs else positionMs,
                                    durationMs = durationMs.coerceAtLeast(1L),
                                    hasPrevious = player?.hasPreviousMediaItem() == true,
                                    hasNext = player?.hasNextMediaItem() == true,
                                    onSeekChanged = { value ->
                                        isScrubbing = true
                                        scrubPositionMs = value.toLong()
                                        interactionTick++
                                    },
                                    onSeekFinished = {
                                        player?.seekTo(scrubPositionMs)
                                        positionMs = scrubPositionMs
                                        isScrubbing = false
                                        interactionTick++
                                    },
                                    onPlayPause = {
                                        val activePlayer = player ?: return@PlayerControlsFooter
                                        haptics.click()
                                        interactionTick++
                                        if (activePlayer.isPlaying) activePlayer.pause() else activePlayer.play()
                                    },
                                    onPrevious = {
                                        haptics.tick()
                                        interactionTick++
                                        player?.seekToPreviousMediaItem()
                                    },
                                    onNext = {
                                        haptics.tick()
                                        interactionTick++
                                        player?.seekToNextMediaItem()
                                    },
                                    onReplay10 = {
                                        val activePlayer = player ?: return@PlayerControlsFooter
                                        haptics.tick()
                                        interactionTick++
                                        activePlayer.seekTo((activePlayer.currentPosition - (PlayerPrefs.seekStep * 1000L)).coerceAtLeast(0L))
                                    },
                                    onForward10 = {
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
                            aspectMode = aspectMode,
                            playbackSpeed = playbackSpeed,
                            backgroundAudioEnabled = true,
                            subtitlesActive = false,
                            onMinimize = {
                                haptics.tick()
                                handleMinimize()
                            },
                            onToggleBackgroundAudio = {},
                            onLockControls = {},
                            onRotateClick = {},
                            onCycleAspect = {},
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
                                .then(artSize)
                                .lumenSharedThumbnailBounds(sharedKey),
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            shadowElevation = 0.dp,
                        ) {
                            MediaThumbnail(
                                item = currentMediaItem,
                                shape = RoundedCornerShape(24.dp),
                                targetSizePx = 640,
                                fallbackIconSize = 64.dp,
                                modifier = Modifier.fillMaxSize(),
                            )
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
                            positionMs = if (isScrubbing) scrubPositionMs else positionMs,
                            durationMs = durationMs.coerceAtLeast(1L),
                            hasPrevious = player?.hasPreviousMediaItem() == true,
                            hasNext = player?.hasNextMediaItem() == true,
                            onSeekChanged = { value ->
                                isScrubbing = true
                                scrubPositionMs = value.toLong()
                            },
                            onSeekFinished = {
                                player?.seekTo(scrubPositionMs)
                                positionMs = scrubPositionMs
                                isScrubbing = false
                            },
                            onPlayPause = {
                                val activePlayer = player ?: return@PlayerControlsFooter
                                haptics.click()
                                if (activePlayer.isPlaying) activePlayer.pause() else activePlayer.play()
                            },
                            onPrevious = {
                                haptics.tick()
                                player?.seekToPreviousMediaItem()
                            },
                            onNext = {
                                haptics.tick()
                                player?.seekToNextMediaItem()
                            },
                            onReplay10 = {
                                val activePlayer = player ?: return@PlayerControlsFooter
                                haptics.tick()
                                activePlayer.seekTo((activePlayer.currentPosition - (PlayerPrefs.seekStep * 1000L)).coerceAtLeast(0L))
                            },
                            onForward10 = {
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
                        TextButton(
                            onClick = {
                                haptics.tick()
                                player?.seekTo(0L)
                                positionMs = 0L
                                resumedFromMs = 0L
                                onClearPlaybackPosition(currentMediaItem.id)
                            },
                            modifier = Modifier.testTag("resume_start_over_button"),
                        ) {
                            Icon(
                                imageVector = Ph.ArrowCounterClockwise,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.player_start_over),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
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
                onPickExternalSrt = {
                    srtPickerLauncher.launch(
                        arrayOf("application/x-subrip", "text/plain", "text/*", "*/*"),
                    )
                },
                onOpenDelay = { openSyncPanel(SyncMode.SUBTITLE) },
                onDismiss = { activeSheet = ActivePlayerSheet.NONE },
            )
        }

        ActivePlayerSheet.NONE -> Unit
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoStageWithAspect(
    player: Player?,
    video: VideoItem,
    aspectMode: VideoAspectMode,
    hasRenderedFirstFrame: Boolean,
    sharedKey: MediaSharedElementKey,
    zoom: Float,
    panX: Float,
    panY: Float,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        val targetRatio = when (aspectMode) {
            VideoAspectMode.RATIO_16_9 -> 16f / 9f
            VideoAspectMode.RATIO_4_3 -> 4f / 3f
            else -> null
        }

        val frameModifier = if (targetRatio != null && maxWidth > 0.dp && maxHeight > 0.dp) {
            val containerRatio = maxWidth.value / maxHeight.value
            if (containerRatio > targetRatio) {
                Modifier
                    .height(maxHeight)
                    .width(maxHeight * targetRatio)
            } else {
                Modifier
                    .width(maxWidth)
                    .height(maxWidth / targetRatio)
            }
        } else {
            Modifier.fillMaxSize()
        }

        val contentScale = when (aspectMode) {
            VideoAspectMode.FIT -> ContentScale.Fit
            VideoAspectMode.FILL -> ContentScale.Crop
            VideoAspectMode.STRETCH,
            VideoAspectMode.RATIO_16_9,
            VideoAspectMode.RATIO_4_3,
            -> ContentScale.FillBounds
        }

        // Zoom makes the video itself larger; scaling a layer does not work reliably
        // with a video surface.
        val zoomedModifier = if (zoom > 1f) {
            val baseWidth = if (targetRatio == null) {
                maxWidth
            } else {
                minOf(maxWidth, maxHeight * targetRatio)
            }
            val baseHeight = if (targetRatio == null) {
                maxHeight
            } else {
                minOf(maxHeight, maxWidth / targetRatio)
            }
            val density = LocalDensity.current
            Modifier
                .offset(x = with(density) { panX.toDp() }, y = with(density) { panY.toDp() })
                .requiredSize(baseWidth * zoom, baseHeight * zoom)
        } else {
            frameModifier
        }

        Box(
            modifier = zoomedModifier.lumenSharedThumbnailBounds(sharedKey),
            contentAlignment = Alignment.Center,
        ) {
            if (player != null) {
                ContentFrame(
                    player = player,
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Thumbnail shutter keeps shared element transition seamless until first decoded frame renders
            if (!hasRenderedFirstFrame || player == null) {
                MediaThumbnail(
                    item = video,
                    shape = RoundedCornerShape(0.dp),
                    targetSizePx = 640,
                    fallbackIconSize = 48.dp,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun PlayerTopBar(
    title: String,
    subtitle: String,
    isVideo: Boolean,
    aspectMode: VideoAspectMode,
    playbackSpeed: Float,
    backgroundAudioEnabled: Boolean,
    subtitlesActive: Boolean,
    onMinimize: () -> Unit,
    onToggleBackgroundAudio: () -> Unit,
    onLockControls: () -> Unit,
    onRotateClick: () -> Unit,
    onCycleAspect: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenAudioTracks: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onMinimize,
            modifier = Modifier.testTag("player_minimize_button"),
        ) {
            Icon(
                imageVector = Ph.CaretDown,
                contentDescription = stringResource(R.string.player_cd_minimize),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier.testTag("player_close_button"),
        ) {
            Icon(
                imageVector = Ph.X,
                contentDescription = stringResource(R.string.player_cd_close),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Speed geometric button
            Surface(
                onClick = onOpenSpeed,
                shape = RoundedCornerShape(20.dp),
                color = if (kotlin.math.abs(playbackSpeed - 1.0f) > 0.02f) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (kotlin.math.abs(playbackSpeed - 1.0f) > 0.02f) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                ),
                modifier = Modifier
                    .height(48.dp)
                    .padding(vertical = 6.dp)
                    .testTag("player_speed_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Ph.Gauge,
                        contentDescription = stringResource(R.string.player_cd_speed),
                        tint = if (kotlin.math.abs(playbackSpeed - 1.0f) > 0.02f) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = formatSpeedLabel(playbackSpeed),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            PlayerToolsButton()

            if (isVideo) {
                IconButton(
                    onClick = onToggleBackgroundAudio,
                    modifier = Modifier.testTag("player_background_audio_button"),
                ) {
                    Icon(
                        imageVector = Ph.Headphones,
                        contentDescription = stringResource(R.string.player_cd_background_audio),
                        tint = if (backgroundAudioEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }

                IconButton(
                    onClick = onOpenAudioTracks,
                    modifier = Modifier.testTag("player_audio_tracks_button"),
                ) {
                    Icon(
                        imageVector = Ph.FileAudio,
                        contentDescription = stringResource(R.string.player_cd_audio_tracks),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }

                IconButton(
                    onClick = onOpenSubtitles,
                    modifier = Modifier.testTag("player_subtitles_button"),
                ) {
                    Icon(
                        imageVector = Ph.ClosedCaptioning,
                        contentDescription = stringResource(R.string.player_cd_subtitles),
                        tint = if (subtitlesActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }

                IconButton(
                    onClick = onCycleAspect,
                    modifier = Modifier.testTag("player_aspect_button"),
                ) {
                    Icon(
                        imageVector = Ph.FrameCorners,
                        contentDescription = stringResource(R.string.player_cd_aspect),
                        tint = if (aspectMode != VideoAspectMode.FIT) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }

                IconButton(
                    onClick = onRotateClick,
                    modifier = Modifier.testTag("player_rotate_button"),
                ) {
                    Icon(
                        imageVector = Ph.DeviceRotate,
                        contentDescription = stringResource(R.string.player_cd_rotate),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }

                IconButton(
                    onClick = onLockControls,
                    modifier = Modifier.testTag("player_lock_controls_button"),
                ) {
                    Icon(
                        imageVector = Ph.Lock,
                        contentDescription = stringResource(R.string.player_cd_lock_controls),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerControlsFooter(
    isPlaying: Boolean,
    isScrubbing: Boolean,
    positionMs: Long,
    durationMs: Long,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onSeekChanged: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onReplay10: () -> Unit,
    onForward10: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playInteractionSource = remember { MutableInteractionSource() }
    val playPressed by playInteractionSource.collectIsPressedAsState()
    val playScale by animateFloatAsState(
        targetValue = if (playPressed) 0.92f else 1f,
        animationSpec = LumenMotion.SnappySpring,
        label = "play_button_scale",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Floating scrubbed timestamp preview badge
        AnimatedVisibility(
            visible = isScrubbing,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut(),
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier.padding(bottom = 8.dp),
            ) {
                Text(
                    text = MediaStoreScanner.formatDuration(positionMs),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }

        Slider(
            value = positionMs.coerceIn(0L, durationMs).toFloat(),
            onValueChange = onSeekChanged,
            onValueChangeFinished = onSeekFinished,
            valueRange = 0f..durationMs.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("player_seek_slider"),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = MediaStoreScanner.formatDuration(positionMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = MediaStoreScanner.formatDuration(durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onPrevious,
                enabled = hasPrevious,
                modifier = Modifier.testTag("player_previous_button"),
            ) {
                Icon(
                    imageVector = Ph.SkipBackFill,
                    contentDescription = stringResource(R.string.player_cd_previous),
                    tint = if (hasPrevious) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    },
                    modifier = Modifier.size(30.dp),
                )
            }

            FilledTonalIconButton(
                onClick = onReplay10,
                shape = RoundedCornerShape(20.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("player_replay_10_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Ph.ArrowCounterClockwise,
                        contentDescription = stringResource(R.string.player_cd_replay_10),
                        modifier = Modifier.size(30.dp),
                    )
                    Text(text = "10", fontSize = 8.sp, lineHeight = 8.sp)
                }
            }

            Surface(
                onClick = onPlayPause,
                interactionSource = playInteractionSource,
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .size(66.dp)
                    .graphicsLayer {
                        scaleX = playScale
                        scaleY = playScale
                    }
                    .testTag("player_play_pause_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPlaying) Ph.PauseFill else Ph.PlayFill,
                        contentDescription = stringResource(
                            if (isPlaying) R.string.player_cd_pause else R.string.player_cd_play,
                        ),
                        modifier = Modifier.size(34.dp),
                    )
                }
            }

            FilledTonalIconButton(
                onClick = onForward10,
                shape = RoundedCornerShape(20.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("player_forward_10_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Ph.ArrowClockwise,
                        contentDescription = stringResource(R.string.player_cd_forward_10),
                        modifier = Modifier.size(30.dp),
                    )
                    Text(text = "10", fontSize = 8.sp, lineHeight = 8.sp)
                }
            }

            IconButton(
                onClick = onNext,
                enabled = hasNext,
                modifier = Modifier.testTag("player_next_button"),
            ) {
                Icon(
                    imageVector = Ph.SkipForwardFill,
                    contentDescription = stringResource(R.string.player_cd_next),
                    tint = if (hasNext) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    },
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

fun buildExoMediaItem(
    item: MediaItem,
    externalSubtitle: ExternalSubtitleConfig? = null,
): ExoMediaItem {
    val metadataBuilder = MediaMetadata.Builder()
        .setTitle(item.title)

    when (item) {
        is AudioItem -> {
            metadataBuilder
                .setArtist(item.artist)
                .setAlbumTitle(item.album)
            if (item.albumId > 0L) {
                val artworkUri = ContentUris.withAppendedId(
                    Uri.parse("content://media/external/audio/albumart"),
                    item.albumId,
                )
                metadataBuilder.setArtworkUri(artworkUri)
            }
        }
        is VideoItem -> {
            metadataBuilder.setSubtitle(item.bucketName)
            metadataBuilder.setMediaType(MediaMetadata.MEDIA_TYPE_VIDEO)
        }
    }

    val builder = ExoMediaItem.Builder()
        .setMediaId(item.id.toString())
        .setUri(item.contentUri)
        .setMediaMetadata(metadataBuilder.build())

    if (externalSubtitle != null) {
        val subtitleConfig = ExoMediaItem.SubtitleConfiguration.Builder(externalSubtitle.uri)
            .setMimeType(externalSubtitle.mimeType)
            .setLabel(externalSubtitle.label)
            .setLanguage("und")
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
        builder.setSubtitleConfigurations(listOf(subtitleConfig))
    }
    return builder.build()
}

private fun resolveDisplayName(context: Context, uri: Uri): String? {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx)
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')
}
