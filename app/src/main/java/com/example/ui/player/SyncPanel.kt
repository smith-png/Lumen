package com.example.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.icons.Ph
import com.example.ui.theme.LumenCharcoal
import com.example.ui.theme.LumenCream

enum class SyncMode(val title: String, val heard: String, val seen: String) {
    SUBTITLE("Subtitle delay", "Voice heard", "Text seen"),
    AUDIO("Audio delay", "Sound heard", "Action seen"),
}

/**
 * VLC-style delay controls. Either nudge with the buttons, or tap the two "mark"
 * buttons as each thing happens and the difference is added to the delay.
 */
@Composable
fun SyncPanel(
    mode: SyncMode,
    delayMs: Long,
    currentPositionMs: () -> Long,
    onDelayChange: (Long) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var heardAt by remember(mode) { mutableStateOf<Long?>(null) }
    var seenAt by remember(mode) { mutableStateOf<Long?>(null) }

    fun applyMarks() {
        val heard = heardAt ?: return
        val seen = seenAt ?: return
        // Subtitles move to where the voice was; audio moves to where the action was.
        val change = if (mode == SyncMode.SUBTITLE) heard - seen else seen - heard
        heardAt = null
        seenAt = null
        onDelayChange(delayMs + change)
    }

    Surface(
        modifier = modifier.widthIn(max = 360.dp).testTag("sync_panel"),
        shape = RoundedCornerShape(12.dp),
        color = LumenCharcoal.copy(alpha = 0.86f),
        contentColor = LumenCream,
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = mode.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f).padding(start = 8.dp),
                )
                IconButton(onClick = onClose) {
                    Icon(Ph.X, contentDescription = "Close")
                }
            }
            Text(
                text = (if (delayMs > 0L) "+" else "") + "$delayMs ms",
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "+ is later, − is earlier",
                style = MaterialTheme.typography.labelSmall,
                color = LumenCream.copy(alpha = 0.7f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(-500L to "−500", -50L to "−50", 50L to "+50", 500L to "+500")
                    .forEach { (step, label) ->
                        TextButton(
                            onClick = { onDelayChange(delayMs + step) },
                            contentPadding = PaddingValues(horizontal = 12.dp),
                        ) {
                            Text(label, color = LumenCream)
                        }
                    }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        heardAt = currentPositionMs()
                        applyMarks()
                    },
                ) {
                    Text((if (heardAt != null) "✓ " else "") + mode.heard, color = LumenCream)
                }
                OutlinedButton(
                    onClick = {
                        seenAt = currentPositionMs()
                        applyMarks()
                    },
                ) {
                    Text((if (seenAt != null) "✓ " else "") + mode.seen, color = LumenCream)
                }
            }
            TextButton(
                onClick = {
                    heardAt = null
                    seenAt = null
                    onDelayChange(0L)
                },
            ) {
                Text("Reset", color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
