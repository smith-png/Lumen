package com.example.ui.player

import com.example.ui.icons.Ph
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import com.example.R
import com.example.ui.components.rememberLumenHaptics
import java.util.Locale
import kotlin.math.roundToInt

enum class VideoAspectMode(val labelRes: Int) {
    FIT(R.string.player_aspect_fit),
    FILL(R.string.player_aspect_fill),
    STRETCH(R.string.player_aspect_stretch),
    RATIO_16_9(R.string.player_aspect_16_9),
    RATIO_4_3(R.string.player_aspect_4_3),
    ;

    fun next(): VideoAspectMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

data class SelectableTrackInfo(
    val mediaTrackGroup: TrackGroup,
    val trackIndex: Int,
    val title: String,
    val subtitle: String,
    val isSelected: Boolean,
    val isSupported: Boolean,
)

@OptIn(UnstableApi::class)
fun extractSelectableTracks(
    tracks: Tracks,
    trackType: Int,
    externalSrtLabel: String? = null,
): List<SelectableTrackInfo> {
    val result = mutableListOf<SelectableTrackInfo>()
    var counter = 1

    for (group in tracks.groups) {
        if (group.type != trackType) continue
        for (i in 0 until group.length) {
            val format = group.getTrackFormat(i)
            val isSupported = group.isTrackSupported(i)
            val isSelected = group.isTrackSelected(i)

            val langDisplay = format.language
                ?.takeIf { it.isNotBlank() && it != "und" }
                ?.let { tag -> Locale.forLanguageTag(tag).displayLanguage.takeIf { it.isNotBlank() } }

            val rawLabel = format.label?.takeIf { it.isNotBlank() }
            val fallbackTitle = when (trackType) {
                C.TRACK_TYPE_AUDIO -> "Audio Track $counter"
                C.TRACK_TYPE_TEXT -> externalSrtLabel ?: "Subtitle $counter"
                else -> "Track $counter"
            }

            val title = buildString {
                if (rawLabel != null) {
                    append(rawLabel)
                    if (langDisplay != null && !rawLabel.contains(langDisplay, ignoreCase = true)) {
                        append(" ($langDisplay)")
                    }
                } else if (langDisplay != null) {
                    append(langDisplay)
                } else {
                    append(fallbackTitle)
                }
            }

            val detailParts = buildList {
                format.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US)?.let { add(it) }
                if (trackType == C.TRACK_TYPE_AUDIO && format.channelCount > 0) {
                    add("${format.channelCount}ch")
                }
                if (trackType == C.TRACK_TYPE_AUDIO && format.bitrate > 0) {
                    add("${format.bitrate / 1000} kbps")
                }
                if (!isSupported) {
                    add("Unsupported")
                }
            }

            result.add(
                SelectableTrackInfo(
                    mediaTrackGroup = group.mediaTrackGroup,
                    trackIndex = i,
                    title = title,
                    subtitle = detailParts.joinToString(" • "),
                    isSelected = isSelected,
                    isSupported = isSupported,
                ),
            )
            counter++
        }
    }
    return result
}

data class PlayerErrorInfo(
    val title: String,
    val message: String,
)

@OptIn(UnstableApi::class)
fun mapPlaybackException(
    error: PlaybackException,
    mimeType: String,
    unsupportedTitle: String,
    unsupportedBodyTemplate: String,
    missingTitle: String,
    missingBody: String,
    genericMessage: String,
): PlayerErrorInfo {
    return when (error.errorCode) {
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        -> {
            val formatLabel = mimeType.ifBlank { "unknown format" }
            PlayerErrorInfo(
                title = unsupportedTitle,
                message = String.format(Locale.US, unsupportedBodyTemplate, formatLabel),
            )
        }

        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
        PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
        -> PlayerErrorInfo(
            title = missingTitle,
            message = missingBody,
        )

        else -> PlayerErrorInfo(
            title = unsupportedTitle,
            message = error.localizedMessage?.takeIf { it.isNotBlank() } ?: genericMessage,
        )
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SpeedSelectorSheet(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = rememberLumenHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val presets = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.player_speed_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = formatSpeedLabel(currentSpeed),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                TextButton(
                    onClick = {
                        haptics.tick()
                        onSelectSpeed(1.0f)
                    },
                    modifier = Modifier.testTag("speed_reset_button"),
                ) {
                    Text(
                        text = stringResource(R.string.player_speed_reset),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Slider(
                value = currentSpeed.coerceIn(0.25f, 3.0f),
                onValueChange = { raw ->
                    val stepped = (raw * 20f).roundToInt() / 20f
                    onSelectSpeed(stepped.coerceIn(0.25f, 3.0f))
                },
                valueRange = 0.25f..3.0f,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("speed_slider"),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("0.25×", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("1.0×", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("3.0×", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Spacer(modifier = Modifier.height(18.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                presets.forEach { preset ->
                    val selected = kotlin.math.abs(currentSpeed - preset) < 0.02f
                    Surface(
                        onClick = {
                            haptics.tick()
                            onSelectSpeed(preset)
                        },
                        shape = RoundedCornerShape(20.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("speed_preset_$preset"),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        ) {
                            Text(
                                text = formatSpeedLabel(preset),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioTrackSelectorSheet(
    audioTracks: List<SelectableTrackInfo>,
    onSelectTrack: (SelectableTrackInfo) -> Unit,
    onOpenDelay: () -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = rememberLumenHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = stringResource(R.string.player_audio_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Spacer(modifier = Modifier.height(14.dp))

            AudioEffectsControls()
            Spacer(modifier = Modifier.height(14.dp))

            OutlinedButton(
                onClick = {
                    onOpenDelay()
                },
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("audio_delay_button"),
            ) {
                Text(text = "Audio delay", style = MaterialTheme.typography.labelLarge)
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (audioTracks.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Ph.FileAudio,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.player_audio_none),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                audioTracks.forEachIndexed { idx, track ->
                    TrackOptionRow(
                        title = track.title,
                        subtitle = track.subtitle,
                        selected = track.isSelected,
                        enabled = track.isSupported,
                        onClick = {
                            haptics.click()
                            onSelectTrack(track)
                            onDismiss()
                        },
                        testTag = "audio_track_option_$idx",
                    )
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleSelectorSheet(
    subtitleTracks: List<SelectableTrackInfo>,
    subtitlesDisabled: Boolean,
    onDisableSubtitles: () -> Unit,
    onSelectSubtitle: (SelectableTrackInfo) -> Unit,
    onPickExternalSrt: () -> Unit,
    onOpenDelay: () -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = rememberLumenHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(
                text = stringResource(R.string.player_subtitles_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedButton(
                onClick = {
                    onOpenDelay()
                },
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("subtitle_delay_button"),
            ) {
                Text(text = "Subtitle delay", style = MaterialTheme.typography.labelLarge)
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = {
                    haptics.click()
                    onPickExternalSrt()
                },
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("load_external_srt_button"),
            ) {
                Icon(
                    imageVector = Ph.FileArrowUp,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.player_load_srt),
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            val offSelected = subtitlesDisabled || subtitleTracks.none { it.isSelected }
            TrackOptionRow(
                title = stringResource(R.string.player_subtitles_off),
                subtitle = "",
                selected = offSelected,
                enabled = true,
                leadingIcon = Ph.SubtitlesSlash,
                onClick = {
                    haptics.tick()
                    onDisableSubtitles()
                    onDismiss()
                },
                testTag = "subtitle_option_off",
            )

            if (subtitleTracks.isEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.player_subtitles_none),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                )
            } else {
                subtitleTracks.forEachIndexed { idx, track ->
                    TrackOptionRow(
                        title = track.title,
                        subtitle = track.subtitle,
                        selected = !subtitlesDisabled && track.isSelected,
                        enabled = track.isSupported,
                        leadingIcon = Ph.ClosedCaptioning,
                        onClick = {
                            haptics.click()
                            onSelectSubtitle(track)
                            onDismiss()
                        },
                        testTag = "subtitle_option_$idx",
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            Text("Appearance", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            SubtitleStyleControls()
        }
    }
}

@Composable
private fun TrackOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(20.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = when {
                        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (selected) {
                Icon(
                    imageVector = Ph.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
fun UnsupportedFormatErrorCard(
    errorInfo: PlayerErrorInfo,
    hasNext: Boolean,
    onNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberLumenHaptics()
    Box(
        modifier = modifier.padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .testTag("player_error_card"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.size(56.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Ph.WarningCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = errorInfo.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = errorInfo.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(22.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.tick()
                            onClose()
                        },
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("error_close_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.player_error_close),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    if (hasNext) {
                        Button(
                            onClick = {
                                haptics.click()
                                onNext()
                            },
                            shape = RoundedCornerShape(20.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("error_next_button"),
                        ) {
                            Icon(
                                imageVector = Ph.SkipForwardFill,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(text = stringResource(R.string.player_error_next))
                        }
                    }
                }
            }
        }
    }
}

fun formatSpeedLabel(speed: Float): String {
    val formatted = if ((speed * 100f).roundToInt() % 25 == 0 && (speed * 10f).roundToInt() % 10 == 0) {
        String.format(Locale.US, "%.1f", speed)
    } else if ((speed * 100f).roundToInt() % 10 == 0) {
        String.format(Locale.US, "%.1f", speed)
    } else {
        String.format(Locale.US, "%.2f", speed)
    }
    return "${formatted}×"
}
