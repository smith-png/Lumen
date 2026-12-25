package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import com.example.ui.icons.Ph
import com.example.ui.theme.LumenCharcoal
import com.example.ui.theme.LumenCream
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PlaybackPositionStore
import com.example.data.WatchState
import com.example.model.VideoItem
import kotlinx.coroutines.launch

private var lastProgress = emptyMap<Long, WatchState>()

@Composable
fun rememberWatchProgress(): Map<Long, WatchState> {
    val context = LocalContext.current.applicationContext
    val flow = remember(context) { PlaybackPositionStore(context).progress }
    val progress by flow.collectAsState(initial = lastProgress)
    SideEffect { lastProgress = progress }
    return progress
}

private var lastWatched = emptySet<Long>()

@Composable
fun rememberWatched(): Set<Long> {
    val context = LocalContext.current.applicationContext
    val flow = remember(context) { PlaybackPositionStore(context).watched }
    val watched by flow.collectAsState(initial = lastWatched)
    SideEffect { lastWatched = watched }
    return watched
}

private fun fraction(video: VideoItem, state: WatchState?): Float =
    if (state == null || video.durationMs <= 0L) 0f
    else (state.positionMs.toFloat() / video.durationMs).coerceIn(0f, 1f)

/** Partly watched videos, newest first. Finished ones (over 95%) drop out. */
fun continueWatching(videos: List<VideoItem>, progress: Map<Long, WatchState>): List<VideoItem> =
    videos.filter { fraction(it, progress[it.id]).let { f -> f > 0f && f <= 0.95f } }
        .sortedByDescending { progress[it.id]?.playedAt ?: 0L }
        .take(10)

@Composable
fun WatchBar(video: VideoItem, modifier: Modifier = Modifier, compact: Boolean = false) {
    val done = fraction(video, rememberWatchProgress()[video.id])
    if (video.id in rememberWatched() && (done == 0f || done > 0.95f)) {
        Box(modifier.fillMaxWidth()) {
            Surface(
                modifier = Modifier.align(Alignment.BottomStart).padding(if (compact) 4.dp else 8.dp),
                shape = RoundedCornerShape(50),
                color = LumenCharcoal.copy(alpha = 0.90f),
            ) {
                Row(
                    Modifier.padding(horizontal = if (compact) 5.dp else 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Ph.Check, if (compact) "Watched" else null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                    if (!compact) {
                        Text("Watched", Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelMedium, color = LumenCream)
                    }
                }
            }
        }
    } else if (done > 0f) {
        val colors = lineBarColors()
        Canvas(modifier.padding(horizontal = 10.dp, vertical = 5.dp).fillMaxWidth().height(4.dp)) {
            drawLineBar(done, colors)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContinueWatchingRow(videos: List<VideoItem>, onPlay: (VideoItem) -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val progress = rememberWatchProgress()
    val large = LocalConfiguration.current.screenWidthDp >= 840
    val cardWidth = if (large) 340.dp else 196.dp
    // Its own card, so it reads as a separate area above the library.
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Continue watching", style = MaterialTheme.typography.titleMedium)
        // A newly watched video goes to the front; bring the row back so it is visible.
        val rowState = rememberLazyListState()
        LaunchedEffect(videos.firstOrNull()?.id) { rowState.scrollToItem(0) }
        LazyRow(state = rowState, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(videos, key = { it.id }) { video ->
                var menu by remember { mutableStateOf(false) }
                val minutes = (video.durationMs - (progress[video.id]?.positionMs ?: 0L)) / 60_000L
                Column(
                    Modifier.width(cardWidth)
                        .combinedClickable(onClick = { onPlay(video) }, onLongClick = { menu = true }),
                ) {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                        MediaThumbnail(
                            item = video,
                            shape = RoundedCornerShape(20.dp),
                            targetSizePx = if (large) 720 else 480,
                            fallbackIconSize = 30.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                        WatchBar(video, Modifier.align(Alignment.BottomCenter))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(video.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(horizontal = 2.dp))
                    Text("${minutes.coerceAtLeast(1L)} min left",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 2.dp))
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Remove") },
                            onClick = {
                                menu = false
                                scope.launch { PlaybackPositionStore(context).clearPosition(video.id) }
                            },
                        )
                    }
                }
            }
        }
    }
    }
}
