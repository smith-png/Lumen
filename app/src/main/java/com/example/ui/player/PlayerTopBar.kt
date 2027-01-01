package com.example.ui.player

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.icons.Ph
import kotlin.math.abs

@Composable
internal fun PlayerTopBar(
    title: String,
    subtitle: String,
    isVideo: Boolean,
    playbackSpeed: Float,
    subtitlesActive: Boolean,
    onMinimize: () -> Unit,
    onLockControls: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenOptions: () -> Unit,
    onOpenAudioTracks: () -> Unit,
    onOpenSubtitles: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    roomCount: Int = 0,
    onTogether: (() -> Unit)? = null,
) {
    val narrow = LocalConfiguration.current.screenWidthDp < 600
    val actions: @Composable () -> Unit = {
        PillGroup(modifier = if (narrow) Modifier.fillMaxWidth() else Modifier) {
            Row(
                modifier = if (narrow) Modifier.fillMaxWidth() else Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = if (narrow) Arrangement.SpaceBetween else Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
            if (!com.example.together.Together.locked) {
            // Speed geometric button
            val speedSource = remember { MutableInteractionSource() }
            val speedDescription = stringResource(R.string.player_cd_speed) + " " + formatSpeedLabel(playbackSpeed)
            val speedChanged = kotlin.math.abs(playbackSpeed - 1.0f) > 0.02f
            val speedColor = if (speedChanged) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
            Box(
                modifier = Modifier
                    .height(44.dp)
                    .raised(
                        speedSource,
                        if (speedChanged) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                        RoundedCornerShape(20.dp),
                    )
                    .clickable(speedSource, LocalIndication.current, onClick = onOpenSpeed)
                    .testTag("player_speed_button"),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatSpeedLabel(playbackSpeed),
                        modifier = Modifier.padding(horizontal = 4.dp).semantics { contentDescription = speedDescription },
                        style = MaterialTheme.typography.labelMedium,
                        color = speedColor,
                    )
                }
            }
            }

            if (isVideo) {
                PillButton(
                    onClick = onOpenSubtitles,
                    modifier = Modifier.testTag("player_subtitles_button"),
                    active = subtitlesActive,
                ) {
                    Icon(
                        imageVector = Ph.ClosedCaptioning,
                        contentDescription = stringResource(R.string.player_cd_subtitles),
                    )
                }

                PillButton(
                    onClick = onOpenAudioTracks,
                    modifier = Modifier.testTag("player_audio_tracks_button"),
                ) {
                    Icon(
                        imageVector = Ph.FileAudio,
                        contentDescription = stringResource(R.string.player_cd_audio_tracks),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }

                PillButton(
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

            if (onTogether != null) {
                PillButton(onClick = onTogether, active = roomCount > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Ph.UsersThree, "Watch together")
                        if (roomCount > 0) Text(" $roomCount", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            PlayerToolsButton(onClick = onOpenOptions)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PillGroup {
                PillButton(onClick = onMinimize, modifier = Modifier.testTag("player_minimize_button")) {
                    Icon(Ph.CaretDown, stringResource(R.string.player_cd_minimize))
                }
                if (!narrow) {
                PillButton(onClick = onClose, modifier = Modifier.testTag("player_close_button")) {
                    Icon(Ph.X, stringResource(R.string.player_cd_close))
                }
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = com.example.ui.components.friendlyTitle(title),
                style = MaterialTheme.typography.titleMedium.overVideo(),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (narrow) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium.overVideo(),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
            if (!narrow) {
                Spacer(modifier = Modifier.width(10.dp))
                actions()
            } else {
                Spacer(modifier = Modifier.width(10.dp))
                PillGroup {
                    PillButton(onClick = onClose, modifier = Modifier.testTag("player_close_button")) {
                        Icon(Ph.X, stringResource(R.string.player_cd_close))
                    }
                }
            }
        }
        if (narrow) actions()
        if (com.example.together.Together.locked) {
            // A blocked action outlines this notice instead of adding a second one.
            val flash = remember { androidx.compose.animation.core.Animatable(0f) }
            val tick = com.example.together.Together.blockedTick
            LaunchedEffect(tick) {
                if (android.os.SystemClock.elapsedRealtime() - com.example.together.Together.blockedAt < 1000) {
                    flash.animateTo(1f, androidx.compose.animation.core.tween(120))
                    kotlinx.coroutines.delay(900)
                    flash.animateTo(0f, androidx.compose.animation.core.tween(400))
                } else flash.snapTo(0f)
            }
            Surface(
                border = androidx.compose.foundation.BorderStroke(
                    2.dp, MaterialTheme.colorScheme.primary.copy(alpha = flash.value),
                ),
                shape = androidx.compose.foundation.shape.CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(
                    "Host controls playback",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}
