package com.example.ui.player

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Repeat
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

@Composable
fun PlayerToolsButton(onClick: () -> Unit) {
    val active = PlayerTools.sleepEndsAt != null || PlayerTools.sleepAtEnd || PlayerTools.pointA != null
    PillButton(onClick = onClick, active = active, modifier = Modifier.testTag("player_options_button")) {
        Icon(Icons.Filled.MoreVert, contentDescription = "Player options")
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

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures(onTap = { onDismiss() }) }
                .pointerInput(Unit) { detectDragGestures { change, _ -> change.consume() } },
        )
        Surface(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .systemBarsPadding()
                .displayCutoutPadding()
                .padding(10.dp)
                .widthIn(max = 320.dp)
                .fillMaxWidth()
                .fillMaxHeight()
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

                Heading("Playback")
                Tiles {
                    if (activity != null && PlayerTools.videoSize != null && PlayerTools.canPip(activity)) {
                        Tile("Mini window", Icons.Filled.PictureInPictureAlt) {
                            onDismiss()
                            PlayerTools.enterPip(activity)
                        }
                    }
                    Tile("Queue", Icons.AutoMirrored.Filled.QueueMusic) {
                        onDismiss()
                        ItemActions.showQueue = true
                    }
                    val a = PlayerTools.pointA
                    val b = PlayerTools.pointB
                    val label = if (a == null) "Set A" else if (b == null) "Set B" else "Clear A-B"
                    Tile(label, Icons.Filled.Repeat, active = a != null) {
                        when {
                            a == null -> PlayerTools.pointA = PlayerTools.positionMs
                            b != null -> PlayerTools.clearRepeat()
                            PlayerTools.positionMs > a + 1000 -> PlayerTools.pointB = PlayerTools.positionMs
                        }
                    }
                }
                if (PlayerTools.pointA != null && PlayerTools.pointB == null) {
                    Row { Chip("Clear A", false) { PlayerTools.clearRepeat() } }
                }

                if (screen != null) {
                    Heading("Screen")
                    Tiles {
                        Tile(screen.fitLabel, Ph.FrameCorners, screen.fitChanged, screen.onFit)
                        Tile("Rotate", Ph.DeviceRotate, screen.rotationLocked, screen.onRotate)
                        Tile("Audio only", Ph.Headphones, screen.audioOnly, screen.onAudioOnly)
                    }
                }

                SleepSection()
            }
        }
    }
}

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
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("Off", off) { PlayerTools.cancelSleep() }
        listOf(15, 30).forEach { m ->
            Chip("$m min", endsAt != null && PlayerTools.sleepMinutes == m) { PlayerTools.startSleep(m) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(45, 60).forEach { m ->
            Chip("$m min", endsAt != null && PlayerTools.sleepMinutes == m) { PlayerTools.startSleep(m) }
        }
    }
    Row {
        Chip("End of video", PlayerTools.sleepAtEnd) {
            PlayerTools.cancelSleep()
            PlayerTools.sleepAtEnd = true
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
            .raised(source, if (active) colors.primary else colors.surfaceContainerHigh, RoundedCornerShape(18.dp))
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

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .height(40.dp)
            .raised(source, if (selected) colors.primary else colors.surfaceContainerHigh, RoundedCornerShape(20.dp))
            .clickable(source, LocalIndication.current, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) colors.onPrimary else colors.onSurface)
    }
}
