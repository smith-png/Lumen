package com.example.playback

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Rational
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Player

/** Sleep timer, A-B repeat and picture-in-picture state, shared by the service and the player. */
object PlayerTools {
    var sleepEndsAt by mutableStateOf<Long?>(null)
    var sleepAtEnd by mutableStateOf(false)
    var sleepMinutes by mutableStateOf(0) // the chip picked for the running timer
    var pointA by mutableStateOf<Long?>(null)
    var pointB by mutableStateOf<Long?>(null)
    var repeatMode by mutableStateOf(Player.REPEAT_MODE_OFF)
    var shuffle by mutableStateOf(false)
    var positionMs = 0L
    var currentKey by mutableStateOf<String?>(null)
    var currentTitle = ""
    var currentUri: android.net.Uri? = null
    var frameMs = 33L
    var seekRequest: Long? = null
    var pauseRequest = false
    var toggleRequest = false
    var studyMinutes by mutableStateOf(0)
    var breakDue = false
    private var studiedMs = 0L
    private var lastTick = 0L

    fun setStudy(minutes: Int) {
        studyMinutes = minutes
        studiedMs = 0L
    }
    var isPlaying = false
    var videoSize: Pair<Int, Int>? = null // set while a video is full screen
    private var mediaId: String? = null

    fun startSleep(minutes: Int) {
        sleepAtEnd = false
        sleepMinutes = minutes
        sleepEndsAt = SystemClock.elapsedRealtime() + minutes * 60_000L
    }

    fun cancelSleep() {
        sleepAtEnd = false
        sleepEndsAt = null
    }

    fun clearRepeat() {
        pointA = null
        pointB = null
    }

    /** Runs in the service, so it keeps working in the background. */
    fun tick(player: Player) {
        val id = player.currentMediaItem?.mediaId
        if (id != mediaId) {
            mediaId = id
            clearRepeat()
        }
        currentKey = id
        currentTitle = player.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty()
        currentUri = player.currentMediaItem?.localConfiguration?.uri
        if (pauseRequest) {
            player.pause()
            pauseRequest = false
        }
        if (toggleRequest) {
            if (player.isPlaying) player.pause() else player.play()
            toggleRequest = false
        }
        seekRequest?.let {
            player.seekTo(it.coerceAtLeast(0L))
            seekRequest = null
        }
        positionMs = player.currentPosition
        val now = SystemClock.elapsedRealtime()
        if (studyMinutes > 0 && player.isPlaying && lastTick > 0L) studiedMs += (now - lastTick).coerceAtMost(1_000L)
        lastTick = now
        if (studyMinutes > 0 && studiedMs >= studyMinutes * 60_000L) {
            player.pause()
            studiedMs = 0L
            breakDue = true
        }
        isPlaying = player.isPlaying
        sleepEndsAt?.let {
            if (SystemClock.elapsedRealtime() >= it) {
                player.pause()
                sleepEndsAt = null
            }
        }
        val a = pointA
        val b = pointB
        if (a != null && b != null && positionMs >= b) player.seekTo(a)
    }

    fun canPip(activity: Activity) = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    fun enterPip(activity: Activity) {
        val (w, h) = videoSize ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !canPip(activity)) return
        val ratio = if (w > 0 && h > 0) (w.toFloat() / h).coerceIn(0.42f, 2.38f) else 16f / 9f
        runCatching {
            activity.enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .setAspectRatio(Rational((ratio * 1000).toInt(), 1000))
                    .build(),
            )
        }
    }
}
