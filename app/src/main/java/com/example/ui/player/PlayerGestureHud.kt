package com.example.ui.player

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Replay10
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
                clamped < 0.3f -> Icons.Rounded.BrightnessLow
                clamped < 0.7f -> Icons.Rounded.BrightnessMedium
                else -> Icons.Rounded.BrightnessHigh
            }
            PlayerGestureKind.VOLUME -> when {
                percent == 0 -> Icons.AutoMirrored.Rounded.VolumeOff
                clamped < 0.5f -> Icons.AutoMirrored.Rounded.VolumeDown
                else -> Icons.AutoMirrored.Rounded.VolumeUp
            }
            PlayerGestureKind.NONE -> Icons.Rounded.BrightnessMedium
        }

        val label = when (kind) {
            PlayerGestureKind.BRIGHTNESS -> stringResource(R.string.player_brightness_label)
            PlayerGestureKind.VOLUME -> stringResource(R.string.player_volume_label)
            PlayerGestureKind.NONE -> ""
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = com.example.ui.theme.LumenCharcoal.copy(alpha = 0.92f),
            border = BorderStroke(1.dp, com.example.ui.theme.CharcoalOutline),
            modifier = Modifier
                .width(64.dp)
                .testTag("gesture_hud_${kind.name.lowercase()}"),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (percent == 0 && kind == PlayerGestureKind.VOLUME) {
                        com.example.ui.theme.CreamMutedInk
                    } else {
                        com.example.ui.theme.LumenMatteOrange
                    },
                    modifier = Modifier.size(22.dp),
                )

                Box(
                    modifier = Modifier
                        .width(8.dp)
                        .height(128.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(com.example.ui.theme.CharcoalHighest),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(fraction = animatedFill)
                            .clip(RoundedCornerShape(4.dp))
                            .background(com.example.ui.theme.LumenMatteOrange),
                    )
                }

                Text(
                    text = "$percent%",
                    style = MaterialTheme.typography.labelMedium,
                    color = com.example.ui.theme.LumenCream,
                )
            }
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
            shape = RoundedCornerShape(10.dp),
            color = com.example.ui.theme.LumenCharcoal.copy(alpha = 0.90f),
            border = BorderStroke(1.dp, com.example.ui.theme.LumenMatteOrange.copy(alpha = 0.65f)),
            modifier = Modifier.testTag("double_tap_seek_feedback"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (direction == DoubleTapSeekDirection.BACKWARD) {
                        Icons.Rounded.Replay10
                    } else {
                        Icons.Rounded.Forward10
                    },
                    contentDescription = null,
                    tint = com.example.ui.theme.LumenMatteOrange,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (direction == DoubleTapSeekDirection.BACKWARD) "-10s" else "+10s",
                    style = MaterialTheme.typography.labelLarge,
                    color = com.example.ui.theme.LumenCream,
                )
            }
        }
    }
}
