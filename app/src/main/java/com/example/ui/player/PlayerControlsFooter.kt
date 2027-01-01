package com.example.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MediaStoreScanner
import com.example.ui.icons.Ph

@Composable
internal fun PlayerControlsFooter(
    isPlaying: Boolean,
    isScrubbing: Boolean,
    positionMs: () -> Long, // read in here, so a tick redraws only the footer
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
    barOnly: Boolean = false,
    seekChangeMs: Long = 0L,
) {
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
                MorphText(
                    text = MediaStoreScanner.formatDuration(positionMs()),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }

        Box(contentAlignment = Alignment.CenterStart) {
            LumenSeekBar(
                positionMs = positionMs(),
                durationMs = durationMs,
                onValueChange = onSeekChanged,
                onValueChangeFinished = onSeekFinished,
            )
            if (barOnly) SeekPill(positionMs().toFloat() / durationMs.coerceAtLeast(1L), seekChangeMs)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MorphText(
                text = MediaStoreScanner.formatDuration(positionMs()),
                style = MaterialTheme.typography.labelMedium.overVideo(),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = MediaStoreScanner.formatDuration(durationMs),
                style = MaterialTheme.typography.labelMedium.overVideo(),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        // Guests in a host-only room see progress, not buttons they cannot use.
        if (!com.example.together.Together.locked) {
        // Still measured while only the bar shows, so the bar stays put; not drawn or tappable.
        Column(
            Modifier.layout { measurable, constraints ->
                val placed = measurable.measure(constraints)
                layout(placed.width, placed.height) { if (!barOnly) placed.place(0, 0) }
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
        Spacer(modifier = Modifier.height(18.dp))

        PillGroup(
            modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
            arrangement = Arrangement.SpaceEvenly,
        ) {
            PillButton(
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

            PillButton(
                onClick = onReplay10,
                modifier = Modifier.testTag("player_replay_10_button"),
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

            val corner by androidx.compose.animation.core.animateDpAsState(
                if (isPlaying) 22.dp else 30.dp, label = "play_corner",
            )
            PillButton(
                onClick = onPlayPause,
                active = true,
                size = 76.dp,
                shape = RoundedCornerShape(corner),
                modifier = Modifier.testTag("player_play_pause_button"),
            ) {
                PlayPauseMorph(
                    showPause = isPlaying,
                    description = stringResource(if (isPlaying) R.string.player_cd_pause else R.string.player_cd_play),
                    modifier = Modifier.size(38.dp),
                )
            }

            PillButton(
                onClick = onForward10,
                modifier = Modifier.testTag("player_forward_10_button"),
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

            PillButton(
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
    }
}

/** A soft dark edge so light text stays readable on bright frames. */
@Composable
internal fun TextStyle.overVideo(): TextStyle =
    if (MaterialTheme.colorScheme.onSurface.luminance() < 0.5f) this
    else copy(shadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 2f), 6f))
