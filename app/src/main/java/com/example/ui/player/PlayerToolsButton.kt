package com.example.ui.player

import com.example.ui.components.LumenChip
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.platform.LocalConfiguration
import android.app.Activity
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.playback.PlayerTools
import com.example.ui.components.ItemActions
import com.example.ui.icons.Ph
import kotlinx.coroutines.delay
import androidx.compose.foundation.horizontalScroll
import androidx.media3.common.Player
import com.example.data.PlayerPrefs

@Composable
fun PlayerToolsButton(onClick: () -> Unit) {
    val active = PlayerTools.sleepEndsAt != null || PlayerTools.sleepAtEnd || PlayerTools.pointA != null
    PillButton(onClick = onClick, active = active, modifier = Modifier.testTag("player_options_button")) {
        Icon(Ph.DotsThreeVertical, contentDescription = "Player options")
    }
}

/** The options that only make sense for video. */
class ScreenOptions(
    val fitLabel: String,
    val fitChanged: Boolean,
    val rotationLocked: Boolean,
    val audioOnly: Boolean,
    val onFit: () -> Unit,
    val onRotate: () -> Unit,
    val onAudioOnly: () -> Unit,
)

/** Side panel over the player. Tap outside or press Back to close it. */
@Composable
fun PlayerOptionsPanel(screen: ScreenOptions?, onDismiss: () -> Unit) {
    val activity = LocalContext.current as? Activity
    BackHandler(onBack = onDismiss)
    val inRoom = com.example.together.Together.room?.over == false

    // Upright phones get a card at the bottom; wider windows get one at the side.
    val bottomCard = LocalConfiguration.current.screenWidthDp < 600

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures(onTap = { onDismiss() }) }
                .pointerInput(Unit) { detectDragGestures { change, _ -> change.consume() } },
        )
        Surface(
            modifier = Modifier
                .align(if (bottomCard) Alignment.BottomCenter else Alignment.CenterEnd)
                .systemBarsPadding()
                .displayCutoutPadding()
                .padding(10.dp)
                .widthIn(max = if (bottomCard) 420.dp else 320.dp)
                .fillMaxWidth()
                .pointerInput(Unit) { detectTapGestures() }
                .testTag("player_options_panel"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 12.dp,
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Options", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    PillButton(onClick = onDismiss) { Icon(Ph.X, contentDescription = "Close options") }
                }

                Group("Playback") {
                    Tiles {
                        if (activity != null && PlayerTools.videoSize != null && PlayerTools.canPip(activity)) {
                            Tile("Pop-up", Ph.PictureInPicture) {
                                onDismiss()
                                PlayerTools.enterPip(activity)
                            }
                        }
                        Tile("Queue", Ph.Playlist) {
                            onDismiss()
                            ItemActions.showQueue = true
                        }
                        val mode = PlayerTools.repeatMode
                        val repeatLabel = when (mode) {
                            Player.REPEAT_MODE_ONE -> "Repeat one"
                            Player.REPEAT_MODE_ALL -> "Repeat all"
                            else -> "Repeat off"
                        }
                        Tile(repeatLabel, Ph.Repeat, active = mode != Player.REPEAT_MODE_OFF) {
                            PlayerTools.repeatMode = when (mode) {
                                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                                else -> Player.REPEAT_MODE_OFF
                            }
                        }
                        // Shuffle, skipping and A-B loops would pull a room out of sync.
                        if (!inRoom) Tile("Shuffle", Ph.Shuffle, active = PlayerTools.shuffle) {
                            PlayerTools.shuffle = !PlayerTools.shuffle
                        }
                    }
                    // Music has no Study group, so the loop stays here.
                    if (screen == null && !inRoom) LoopChips()
                }
                Group("Sound") {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LumenChip("Voice boost", PlayerPrefs.voiceBoost, {
                                PlayerPrefs.updateVoiceBoost(!PlayerPrefs.voiceBoost)
                            })
                        if (!inRoom) LumenChip("Skip silence", PlayerPrefs.skipSilence, {
                                PlayerPrefs.updateSkipSilence(!PlayerPrefs.skipSilence)
                            })
                    }
                }
                if (screen != null) {
                    Group("Screen") {
                        Tiles {
                            Tile(screen.fitLabel, Ph.FrameCorners, screen.fitChanged, screen.onFit)
                            Tile("Rotate", Ph.DeviceRotate, screen.rotationLocked, screen.onRotate)
                            Tile("Audio only", Ph.Headphones, screen.audioOnly, screen.onAudioOnly)
                        }
                    }
                }
                if (screen != null) Group("Study") { StudySection(loop = !inRoom) }
                Group(null) { SleepSection() }
            }
        }
    }
}

/** Tap for the start, tap again for the end, once more to clear. */
@Composable
internal fun LoopChips() {
    val a = PlayerTools.pointA
    val b = PlayerTools.pointB
    val label = if (a == null) "A-B loop" else if (b == null) "Set end" else "Clear loop"
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LumenChip(label, a != null, {
            when {
                a == null -> PlayerTools.pointA = PlayerTools.positionMs
                b != null -> PlayerTools.clearRepeat()
                PlayerTools.positionMs > a + 1000 -> PlayerTools.pointB = PlayerTools.positionMs
            }
        })
        if (a != null && b == null) LumenChip("Cancel loop", false, { PlayerTools.clearRepeat() })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SleepSection() {
    val endsAt = PlayerTools.sleepEndsAt
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(endsAt) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(1_000L)
        }
    }
    val left = endsAt?.let { (it - now).coerceAtLeast(0L) / 60_000L + 1 }
    Heading(if (left != null) "Sleep timer: $left min left" else "Sleep timer")

    val off = endsAt == null && !PlayerTools.sleepAtEnd
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LumenChip("Off", off, { PlayerTools.cancelSleep() })
        listOf(15, 30, 45, 60).forEach { m ->
            LumenChip("$m min", endsAt != null && PlayerTools.sleepMinutes == m, { PlayerTools.startSleep(m) })
        }
        LumenChip("End of video", PlayerTools.sleepAtEnd, {
            PlayerTools.cancelSleep()
            PlayerTools.sleepAtEnd = true
        })
    }
}

/** A card around related options. */
@Composable
private fun Group(title: String?, content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (title != null) Heading(title)
            content()
        }
    }
}

@Composable
private fun Heading(text: String) = Text(
    text,
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun Tiles(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)

@Composable
private fun RowScope.Tile(label: String, icon: ImageVector, active: Boolean = false, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    val content = if (active) colors.onPrimary else colors.onSurface
    Column(
        Modifier
            .weight(1f)
            .height(76.dp)
            .raised(source, if (active) colors.primary else colors.surfaceContainerHigh, RoundedCornerShape(20.dp))
            .clickable(source, LocalIndication.current, onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = content)
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
