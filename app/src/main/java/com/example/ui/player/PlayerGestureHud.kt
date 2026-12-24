package com.example.ui.player

import com.example.ui.icons.Ph
import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.LumenMotion
import kotlin.math.roundToInt

enum class PlayerGestureKind {
    NONE,
    BRIGHTNESS,
    VOLUME,
}

enum class DoubleTapSeekDirection {
    NONE,
    BACKWARD,
    FORWARD,
}

class SystemMediaControllerHelper(
    private val context: Context,
    private val activity: Activity?,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun readCurrentVolumeFraction(): Float {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, max)
        return current.toFloat() / max.toFloat()
    }

    fun applyVolumeFraction(fraction: Float): Int {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val targetStep = (fraction.coerceIn(0f, 1f) * max).roundToInt().coerceIn(0, max)
        val currentStep = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (targetStep != currentStep) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
        }
        return targetStep
    }

    fun readCurrentBrightnessFraction(): Float {
        val windowAttr = activity?.window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (windowAttr >= 0f) {
            return windowAttr.coerceIn(0.01f, 1f)
        }
        val sysBrightness = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        }.getOrDefault(128)
        return (sysBrightness.toFloat() / 255f).coerceIn(0.05f, 1f)
    }

    fun applyBrightnessFraction(fraction: Float) {
        val window = activity?.window ?: return
        val params = window.attributes
        params.screenBrightness = fraction.coerceIn(0.01f, 1f)
        window.attributes = params
    }

    fun resetBrightnessOverride() {
        val window = activity?.window ?: return
        val params = window.attributes
        if (params.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
            params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = params
        }
    }
}

@Composable
fun VerticalGestureCapsuleHud(
    kind: PlayerGestureKind,
    fraction: Float,
    modifier: Modifier = Modifier,
) {
    val visible = kind != PlayerGestureKind.NONE
    val clamped = fraction.coerceIn(0f, 1f)
    val animatedFill by animateFloatAsState(
        targetValue = clamped,
        animationSpec = LumenMotion.SnappySpring,
        label = "gesture_hud_fill",
    )
    val percent = (clamped * 100f).roundToInt()

    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(LumenMotion.SnappySpring, initialScale = 0.88f) + fadeIn(),
        exit = scaleOut(LumenMotion.SnappySpring, targetScale = 0.9f) + fadeOut(),
        modifier = modifier,
    ) {
        val icon = when (kind) {
            PlayerGestureKind.BRIGHTNESS -> when {
                clamped < 0.3f -> Ph.SunDim
                clamped < 0.7f -> Ph.Sun
                else -> Ph.SunFill
            }
            PlayerGestureKind.VOLUME -> when {
                percent == 0 -> Ph.SpeakerSlash
                clamped < 0.5f -> Ph.SpeakerLow
                else -> Ph.SpeakerHigh
            }
            PlayerGestureKind.NONE -> Ph.Sun
        }

        val label = when (kind) {
            PlayerGestureKind.BRIGHTNESS -> stringResource(R.string.player_brightness_label)
            PlayerGestureKind.VOLUME -> stringResource(R.string.player_volume_label)
            PlayerGestureKind.NONE -> ""
        }

        Box(
            modifier = Modifier
                .width(52.dp)
                .height(196.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .testTag("gesture_hud_${kind.name.lowercase()}"),
        ) {
            val colors = com.example.ui.components.lineBarColors()
            androidx.compose.foundation.Canvas(
                Modifier.align(Alignment.Center).width(4.dp).height(112.dp),
            ) {
                val (rail, accent, head) = colors
                val corner = androidx.compose.ui.geometry.CornerRadius(size.width / 2f)
                drawRoundRect(rail, cornerRadius = corner)
                val filled = size.height * animatedFill.coerceIn(0f, 1f)
                if (filled > 0f) {
                    drawRoundRect(
                        brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(head, accent), startY = size.height - filled, endY = size.height,
                        ),
                        topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - filled),
                        size = androidx.compose.ui.geometry.Size(size.width, filled),
                        cornerRadius = corner,
                    )
                }
            }
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp),
            )
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp).size(22.dp),
            )
        }
    }
}

@Composable
fun DoubleTapSeekFeedback(
    direction: DoubleTapSeekDirection,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = direction != DoubleTapSeekDirection.NONE,
        enter = scaleIn(LumenMotion.SnappySpring, initialScale = 0.85f) + fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = com.example.ui.theme.LumenCharcoal.copy(alpha = 0.90f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
            modifier = Modifier.testTag("double_tap_seek_feedback"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (direction == DoubleTapSeekDirection.BACKWARD) {
                        Ph.ArrowCounterClockwise
                    } else {
                        Ph.ArrowClockwise
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (direction == DoubleTapSeekDirection.BACKWARD) "-${com.example.data.PlayerPrefs.seekStep}s" else "+${com.example.data.PlayerPrefs.seekStep}s",
                    style = MaterialTheme.typography.labelLarge,
                    color = com.example.ui.theme.LumenCream,
                )
            }
        }
    }
}
