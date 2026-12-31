package com.example.together

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.VideoItem
import com.example.viewmodel.LumenViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Join by code or link: finds the matching video on this device and opens it. */
@Composable
fun JoinHost(viewModel: LumenViewModel = viewModel()) {
    val code = Together.joinCode ?: return
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    var input by remember(code) { mutableStateOf(code) }
    var busy by remember(code) { mutableStateOf(false) }
    var message by remember(code) { mutableStateOf("") }
    var choices by remember(code) { mutableStateOf(emptyList<VideoItem>()) }

    fun watch(video: VideoItem) {
        // Already in this room: the host changed videos, so switch without leaving.
        val room = Together.room?.takeIf { !it.over && it.code == input }
        if (room == null) {
            Together.leave()
            Together.joinWith = video.id.toString() to input
        }
        Together.joinCode = null
        viewModel.playMedia(video, listOf(video), "together")
        room?.rematch(video.id.toString())
    }

    fun find() {
        if (busy || input.length != 6) return
        busy = true
        message = "Finding the room…"
        choices = emptyList()
        scope.launch {
            val file = peekRoom(input)
            if (file == null) {
                message = "No open room with that code."
            } else {
                val videos = ui.videos
                val exact = withContext(Dispatchers.IO) {
                    videos.filter { it.sizeBytes == file.size }
                        .firstOrNull { fileId(context, it.contentUri, it.durationMs)?.hash == file.hash }
                }
                if (exact != null) watch(exact) else {
                    choices = videos.filter { abs(it.durationMs - file.duration) <= 60_000 }
                    message = if (choices.isEmpty()) "You don't have the host's video on this device."
                        else "No exact copy. Pick the closest one."
                }
            }
            busy = false
        }
    }

    LaunchedEffect(code, ui.videos.isNotEmpty()) { if (ui.videos.isNotEmpty()) find() }

    AlertDialog(
        onDismissRequest = { Together.joinCode = null },
        title = { Text("Join room") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(input, { input = it.uppercase().take(6) }, label = { Text("6-character code") }, singleLine = true)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (message.isNotEmpty()) Text(message)
                LazyColumn(Modifier.heightIn(max = 240.dp)) {
                    items(choices) { video ->
                        Text(
                            video.title, Modifier.fillMaxWidth().clickable { watch(video) }.padding(vertical = 10.dp),
                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { find() }, enabled = input.length == 6 && !busy) { Text("Join") } },
        dismissButton = { TextButton(onClick = { Together.joinCode = null }) { Text("Cancel") } },
    )
}
