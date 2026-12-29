package com.example.update

import android.text.format.Formatter
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.BuildConfig
import com.example.ui.components.PillAction
import com.example.ui.components.rememberDialogMotion
import com.example.ui.icons.Ph

internal val UpdateIcon: ImageVector = ImageVector.Builder("Update", 24.dp, 24.dp, 24f, 24f).apply {
    path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.6f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
        moveTo(12f, 4f); lineTo(12f, 15f)
        moveTo(7f, 10.5f); lineTo(12f, 15.5f); lineTo(17f, 10.5f)
        moveTo(5f, 20f); lineTo(19f, 20f)
    }
}.build()

/** Short state for the rail and menu, or null when nothing is waiting. */
internal fun updateStatus(state: UpdateState): String? = when (state) {
    is UpdateState.Available -> "New"
    is UpdateState.Downloading -> "${(state.part * 100).toInt()}%"
    is UpdateState.Ready -> "Ready"
    else -> null
}

@Composable
private fun GlowBar(part: Float) {
    val shown by animateFloatAsState(part, tween(300), label = "part")
    val pulse by rememberInfiniteTransition(label = "glow").animateFloat(
        0.6f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulse",
    )
    val accent = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(Modifier.fillMaxWidth().height(28.dp)) {
        val y = size.height / 2
        val start = 12.dp.toPx()
        val full = size.width - start * 2
        fun line(length: Float, width: Float, color: Color) =
            drawLine(color, Offset(start, y), Offset(start + length, y), width, StrokeCap.Round)
        line(full, 6.dp.toPx(), track)
        if (shown <= 0f) return@Canvas
        val done = full * shown.coerceIn(0f, 1f)
        line(done, 22.dp.toPx(), accent.copy(alpha = 0.08f * pulse))
        line(done, 16.dp.toPx(), accent.copy(alpha = 0.14f * pulse))
        line(done, 11.dp.toPx(), accent.copy(alpha = 0.26f * pulse))
        line(done, 6.dp.toPx(), accent)
        drawCircle(Color.White.copy(alpha = 0.8f * pulse), 2.5.dp.toPx(), Offset(start + done, y))
    }
}

/** The centred update panel, used by the rail, the menu and About. */
@Composable
internal fun UpdateOverlay(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val state = Updater.state
    val (motion, close) = rememberDialogMotion()
    val leave = { close { onDismiss(); Updater.dismiss() } }
    // Opening the panel is asking for a check.
    LaunchedEffect(Unit) {
        if (Updater.state == UpdateState.Idle || Updater.state == UpdateState.UpToDate) Updater.check(context)
    }
    val release = when (state) {
        is UpdateState.Available -> state.release
        is UpdateState.Downloading -> state.release
        is UpdateState.Ready -> state.release
        is UpdateState.Failed -> state.release
        else -> null
    }
    Dialog(leave) {
        Surface(
            motion.widthIn(max = 460.dp).fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                Modifier.animateContentSize().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(release?.let { "Lumen ${it.version}" } ?: "App update", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton(leave) { Icon(Ph.X, "Close") }
                }
                Text(
                    when (state) {
                        UpdateState.UpToDate -> "Version ${BuildConfig.VERSION_NAME} is the latest"
                        is UpdateState.Available -> "${Formatter.formatShortFileSize(context, state.release.size)} \u00b7 ready to download"
                        is UpdateState.Downloading -> "Downloading ${(state.part * 100).toInt()}%"
                        is UpdateState.Ready -> "Checked and ready. If Android asks, allow installs from Lumen, then press Install again."
                        is UpdateState.Failed -> state.message
                        else -> "Checking\u2026"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (release != null && release.notes.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth().heightIn(max = 160.dp).verticalScroll(rememberScrollState())) {
                        Text(release.notes, style = MaterialTheme.typography.bodySmall)
                    }
                }
                when (state) {
                    is UpdateState.Available -> PillAction("Download", { Updater.download(context, state.release) }, Modifier.fillMaxWidth(), primary = true)
                    is UpdateState.Downloading -> {
                        GlowBar(state.part)
                        PillAction("Cancel", { Updater.cancel(context) }, Modifier.fillMaxWidth())
                    }
                    is UpdateState.Ready -> {
                        GlowBar(1f)
                        PillAction("Install", { Updater.install(context, state.file) }, Modifier.fillMaxWidth(), primary = true)
                    }
                    is UpdateState.Failed -> PillAction(
                        "Try again",
                        { state.release?.let { Updater.download(context, it) } ?: Updater.check(context) },
                        Modifier.fillMaxWidth(), primary = true,
                    )
                    else -> {}
                }
            }
        }
    }
}
