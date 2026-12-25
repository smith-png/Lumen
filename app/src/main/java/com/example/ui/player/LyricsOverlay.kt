package com.example.ui.player

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.Companions
import com.example.playback.PlayerTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Current and next lyric line, shown over the artwork. */
@Composable
fun LyricsOverlay(displayName: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    var lines by remember(displayName) { mutableStateOf(emptyList<Pair<Long, String>>()) }
    var position by remember { mutableLongStateOf(0L) }
    LaunchedEffect(displayName) {
        lines = withContext(Dispatchers.IO) { Companions.lyrics(context, displayName) }
        while (lines.isNotEmpty()) {
            position = PlayerTools.positionMs
            delay(250L)
        }
    }
    if (lines.isEmpty()) return
    val at = lines.indexOfLast { it.first <= position }
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(lines.getOrNull(at)?.second ?: "\u266A", Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(lines.getOrNull(at + 1)?.second.orEmpty(), Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
