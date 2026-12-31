package com.example.together

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun WatchTogether(player: Player?, visible: Boolean) {
    if (player == null || BuildConfig.SUPABASE_URL.isBlank() || BuildConfig.SUPABASE_KEY.isBlank()) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var room by remember { mutableStateOf<WatchRoom?>(null) }
    var open by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val item = player.currentMediaItem?.mediaId
    // Leaves when the player closes or moves to another video.
    DisposableEffect(player, item) { onDispose { room?.close(); room = null } }

    fun enter(roomCode: String, host: Boolean) {
        val uri = player.currentMediaItem?.localConfiguration?.uri
        val duration = player.duration
        scope.launch {
            val id = uri?.let { withContext(Dispatchers.IO) { fileId(context, it, duration) } }
            if (id == null || duration <= 0) error = "Could not read this video."
            else { room?.close(); error = ""; room = WatchRoom(player, id, roomCode, host, com.example.share.ShareName.get(context)) }
        }
    }

    Box(Modifier.fillMaxSize().zIndex(9f), contentAlignment = Alignment.CenterEnd) {
        if (visible) FilledTonalButton(onClick = { open = true }, modifier = Modifier.padding(12.dp)) {
            Text(if (room == null) "Watch together" else "Room ${room?.code}")
        }
    }
    if (!open) return
    val r = room
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Watch together") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (r == null) {
                    Text("Each person plays their own copy.")
                    Button(onClick = {
                        enter((1..6).map { "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".random() }.joinToString(""), true)
                    }) { Text("Start a room") }
                    OutlinedTextField(code, { code = it.uppercase().take(6) }, label = { Text("6-character code") }, singleLine = true)
                    Button(onClick = { enter(code, false) }, enabled = code.length == 6) { Text("Join") }
                    if (error.isNotEmpty()) Text(error)
                } else {
                    Text(r.code, style = MaterialTheme.typography.headlineMedium)
                    Text(r.status)
                    if (r.note.isNotEmpty()) Text(r.note)
                    if (!r.over) {
                        Text("You" + if (r.host) " (host)" else "")
                        r.members.values.sortedBy { it.joined }.forEach { m ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val away = android.os.SystemClock.elapsedRealtime() - m.seen > 8000
                                Text(m.name + if (away) " (reconnecting)" else "", Modifier.weight(1f))
                                if (r.host) TextButton(onClick = { r.remove(m.id) }) { Text("Remove") }
                            }
                        }
                        Text("Control: " + if (r.hostOnly) "Host only" else "Everyone")
                        if (r.host) {
                            OutlinedButton(onClick = { r.toggleControl() }) { Text("Change control") }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Pause when someone leaves", Modifier.weight(1f))
                                Switch(r.pauseOnLeave, { r.pauseOnLeave = it })
                            }
                            OutlinedButton(onClick = { r.end() }) { Text("End room") }
                        }
                    }
                    if (r.needsOffset) {
                        Text("Offset: ${r.offsetMs / 1000} s")
                        Slider(r.offsetMs / 1000f, { r.offsetMs = it.toLong() * 1000 }, valueRange = -30f..30f)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("Close") } },
        dismissButton = {
            if (r != null) TextButton(onClick = { r.close(); room = null }) { Text("Leave") }
        },
    )
}
