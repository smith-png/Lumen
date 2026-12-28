package com.example.playback

import androidx.media3.common.Tracks
import android.widget.Toast
import android.os.Looper
import android.os.Handler
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.BackgroundExecutor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.MainActivity
import com.example.data.PlayerPrefs
import java.util.concurrent.Executor

@OptIn(UnstableApi::class)
class LumenPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(
            androidx.media3.session.DefaultMediaNotificationProvider(this)
                .apply { setSmallIcon(com.example.R.drawable.ic_notification) },
        )
        configureBackgroundExecutor(this)

        val trackSelector = DefaultTrackSelector(this)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = ExoPlayer.Builder(this, SyncRenderersFactory(this))
            .setTrackSelector(trackSelector)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.addListener(
            object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    SyncDelays.load(this@LumenPlaybackService, mediaItem?.mediaId)
                    ResumeWidget.remember(this@LumenPlaybackService, mediaItem)
                    val lang = PlayerPrefs.captionLanguage
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !PlayerPrefs.captionsOn)
                        .setPreferredTextLanguage(
                            when (lang) { "English" -> "en"; "Hindi" -> "hi"; else -> null },
                        )
                        .build()
                }

                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                        PlayerTools.sleepAtEnd = false
                    }
                }

                // Say so instead of playing a black screen or silence.
                override fun onTracksChanged(tracks: Tracks) {
                    listOf(C.TRACK_TYPE_VIDEO to "video", C.TRACK_TYPE_AUDIO to "audio").forEach { (type, name) ->
                        val groups = tracks.groups.filter { it.type == type }
                        if (groups.isNotEmpty() && groups.none { it.isSupported }) {
                            val format = groups.first().getTrackFormat(0).sampleMimeType
                                ?.substringAfter('/')?.uppercase() ?: "unknown"
                            Toast.makeText(
                                this@LumenPlaybackService,
                                "This device can't play the $name format: $format",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                    }
                }

                override fun onEvents(player: Player, events: Player.Events) {
                    val isVideo = player.currentMediaItem?.mediaMetadata?.mediaType ==
                        MediaMetadata.MEDIA_TYPE_VIDEO
                    val stopAtEnd = PlayerTools.sleepAtEnd || (isVideo && !PlayerPrefs.autoPlayNext &&
                        player.repeatMode != Player.REPEAT_MODE_ONE)
                    val exo = player as? ExoPlayer ?: return
                    if (exo.pauseAtEndOfMediaItems != stopAtEnd) exo.pauseAtEndOfMediaItems = stopAtEnd
                }
            },
        )

        NowPlayingWidget.player = player
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (!events.containsAny(Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) return
                com.example.wellbeing.Wellbeing.playback(
                    player.isPlaying,
                    player.currentMediaItem?.mediaMetadata?.mediaType == MediaMetadata.MEDIA_TYPE_VIDEO,
                )
            }
        })
        player.addListener(object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.containsAny(
                        Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_IS_PLAYING_CHANGED,
                        Player.EVENT_MEDIA_METADATA_CHANGED,
                    )
                ) NowPlayingWidget.update(this@LumenPlaybackService)
                if (events.contains(Player.EVENT_IS_PLAYING_CHANGED) && !player.isPlaying) {
                    ResumeWidget.refresh(this@LumenPlaybackService)
                }
            }
        })

        AudioEffects.attach(this, player.audioSessionId)
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                AudioEffects.attach(this@LumenPlaybackService, audioSessionId)
            }
        })

        toolsHandler.post(object : Runnable {
            override fun run() {
                PlayerTools.tick(player)
                val rate = player.videoFormat?.frameRate ?: 0f
                PlayerTools.frameMs = if (rate > 0f) (1000f / rate).toLong().coerceAtLeast(1L) else 33L
                if (player.repeatMode != PlayerTools.repeatMode) player.repeatMode = PlayerTools.repeatMode
                if (player.shuffleModeEnabled != PlayerTools.shuffle) player.shuffleModeEnabled = PlayerTools.shuffle
                if (player.skipSilenceEnabled != PlayerPrefs.skipSilence) {
                    player.skipSilenceEnabled = PlayerPrefs.skipSilence
                }
                val stop = PlayerTools.sleepAtEnd || (!PlayerPrefs.autoPlayNext &&
                    player.repeatMode != Player.REPEAT_MODE_ONE &&
                    player.currentMediaItem?.mediaMetadata?.mediaType == MediaMetadata.MEDIA_TYPE_VIDEO)
                if (player.pauseAtEndOfMediaItems != stop) player.pauseAtEndOfMediaItems = stop
                toolsHandler.postDelayed(this, 250)
            }
        })

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null ||
            !player.playWhenReady ||
            player.mediaItemCount == 0 ||
            player.playbackState == Player.STATE_ENDED
        ) {
            stopSelf()
        }
    }

    private val toolsHandler = Handler(Looper.getMainLooper())

    override fun onDestroy() {
        toolsHandler.removeCallbacksAndMessages(null)
        PlayerTools.cancelSleep()
        AudioEffects.release()
        com.example.wellbeing.Wellbeing.playback(false, false)
        NowPlayingWidget.player = null
        NowPlayingWidget.draw(this)
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    internal companion object {
        private const val CAR_CONNECTION_AUTHORITY = "androidx.car.app.connection"
        private const val AUTO_OBSERVER_PREFIX = "androidx.media3.session.AndroidAutoConnectionStateObserver"

        @Volatile
        private var executorConfigured = false

        fun configureBackgroundExecutor(context: Context) {
            if (executorConfigured) return
            synchronized(this) {
                if (executorConfigured) return
                val hasCarProvider = runCatching {
                    context.packageManager.resolveContentProvider(CAR_CONNECTION_AUTHORITY, 0) != null
                }.getOrDefault(false)

                if (!hasCarProvider) {
                    val defaultExecutor = BackgroundExecutor.get()
                    BackgroundExecutor.set(
                        Executor { command ->
                            if (command.javaClass.name.startsWith(AUTO_OBSERVER_PREFIX)) {
                                return@Executor
                            }
                            defaultExecutor.execute(command)
                        },
                    )
                }
                executorConfigured = true
            }
        }
    }
}
