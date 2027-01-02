package com.example.together

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.VideoItem
import com.example.share.QrScanner
import com.example.viewmodel.LumenViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private val inLink = Regex("[?&]room=([A-Za-z0-9]{6})(?![A-Za-z0-9])")
private val bare = Regex("[A-Za-z0-9]{6}")

/** The room code in a shared link or message. */
private fun linkCode(text: String) = inLink.find(text)?.groupValues?.get(1)?.uppercase()

/** Join by code, link or QR: finds the matching video on this device and opens it. */
@Composable
fun JoinHost(viewModel: LumenViewModel = viewModel()) {
    if (Together.passwordChanged) {
        if (Together.unlocked) Together.passwordChanged = false
        else PasswordDialog("Password changed", "Enter the new password to keep using Watch together.", "Unlock") {
            Together.passwordChanged = false
        }
        return
    }
    val code = Together.joinCode ?: return
    if (!Together.unlocked) {
        PasswordDialog(
            if (code.length == 6) "Join room $code" else "Join a room",
            "Enter the password for ${Together.current.label} and you’ll go straight in.",
            "Unlock and join",
        ) { Together.joinCode = null }
        return
    }
    val context = LocalContext.current
    val app = context.applicationContext
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    var input by remember(code) { mutableStateOf(code) }
    var busy by remember(code) { mutableStateOf(false) }
    var scanning by remember(code) { mutableStateOf(false) }
    var message by remember(code) { mutableStateOf("") }
    var room by remember(code) { mutableStateOf<RoomInfo?>(null) }
    var exact by remember(code) { mutableStateOf<VideoItem?>(null) }
    var choices by remember(code) { mutableStateOf(emptyList<VideoItem>()) }

    fun watch(video: VideoItem) {
        // Already in this room: the host changed videos, so switch without leaving.
        val current = Together.room?.takeIf { !it.over && it.code == input && it.server == Together.current }
        if (current == null) {
            Together.leave()
            Together.joinWith = video.id.toString() to input
        }
        Together.joinCode = null
        viewModel.playMedia(video, listOf(video), "together")
        current?.rematch(video.id.toString())
    }

    fun find() {
        if (busy || input.length != 6) return
        val wanted = input
        busy = true
        message = "Finding the room…"
        room = null
        exact = null
        choices = emptyList()
        scope.launch {
            val found = peekRoom(wanted)
            if (found == null) {
                message = "No open room with that code."
            } else {
                val videos = ui.videos
                val match = withContext(Dispatchers.IO) {
                    videos.filter { it.sizeBytes == found.file.size }
                        .firstOrNull { fileId(app, it.contentUri, it.durationMs)?.hash == found.file.hash }
                }
                message = ""
                if (match != null && Together.room?.let { !it.over && it.code == wanted && it.server == Together.current } == true) {
                    watch(match)
                } else {
                    room = found
                    exact = match
                    // A video with no known length stays in the list.
                    if (match == null) choices = videos.filter {
                        it.durationMs <= 0 || abs(it.durationMs - found.file.duration) <= 60_000
                    }
                }
            }
            busy = false
        }
    }

    fun type(value: String) {
        val linked = linkCode(value)
        val next = linked ?: value.filter { it.isLetterOrDigit() }.uppercase().take(6)
        if (busy) return
        if (linked != null) {
            val before = Together.current
            if (!Together.useLink(value)) { message = "This room link is broken."; return }
            if (before != Together.current) {
                // Reopens for the link's server, asking for its password if needed.
                input = next
                Together.joinCode = next
                if (next == code) find()
                return
            }
        }
        if (next == input) return
        input = next
        message = ""
        room = null
        if (next.length == 6) find()
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        scanning = granted
        if (!granted) message = "Allow the camera to scan a QR code."
    }

    LaunchedEffect(code, ui.videos.isNotEmpty()) { if (ui.videos.isNotEmpty()) find() }

    Dialog(onDismissRequest = { Together.joinCode = null }) {
        Surface(shape = RoundedCornerShape(36.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(
                Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val found = room
                val tall = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                if (scanning) {
                    Text("Scan the room QR", style = MaterialTheme.typography.headlineSmall)
                    QrScanner(
                        accept = { text ->
                            val scanned = linkCode(text)
                            if (scanned != null) {
                                scanning = false
                                if (scanned == input && Server.fromLink(text) == Together.current) find() else type(text)
                            }
                            scanned != null
                        },
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(28.dp)),
                    )
                    FilledTonalButton({ scanning = false }, tall) { Text("Type the code instead") }
                } else if (found == null) {
                    Text("Join room", style = MaterialTheme.typography.headlineSmall)
                    CodeBoxes(input, ::type)
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (message.isNotEmpty()) Text(message)
                    if (input.length == 6 && !busy) FilledTonalButton({ find() }, tall) { Text("Try again") }
                    Button({
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                            PackageManager.PERMISSION_GRANTED) scanning = true
                        else camera.launch(Manifest.permission.CAMERA)
                    }, tall, enabled = !busy) { Text("Scan QR") }
                    FilledTonalButton({
                        val text = clipboard.getText()?.text.orEmpty().trim()
                        val pasted = linkCode(text) ?: text.takeIf { bare.matches(it) }?.uppercase()
                        if (pasted == null) message = "No room link on the clipboard."
                        else if (pasted == input && (linkCode(text) == null || Server.fromLink(text) == Together.current)) find()
                        else type(text)
                    }, tall, enabled = !busy) { Text("Paste link") }
                    TextButton({ Together.joinCode = null }, Modifier.align(Alignment.End)) { Text("Cancel") }
                } else {
                    Text(
                        if (found.host.isBlank()) "Room found" else "${found.host}'s room",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(input, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (found.note.isNotBlank()) NoteCard(found.note)
                    val match = exact
                    if (match != null) {
                        Text("Exact copy on this device", style = MaterialTheme.typography.titleMedium)
                        Text(match.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Button({ watch(match) }, tall) { Text("Join and watch") }
                    } else if (choices.isEmpty()) {
                        Text("You don't have the host's video on this device.")
                        FilledTonalButton({ find() }, tall) { Text("Check again") }
                    } else {
                        Text("No exact copy. Pick the closest one.")
                        choices.forEach { video ->
                            Text(
                                video.title,
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable { watch(video) }.padding(16.dp),
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    TextButton({ Together.joinCode = null }, Modifier.align(Alignment.End)) { Text("Cancel") }
                }
            }
        }
    }
}

/** Six boxes drawn over one text field. */
@Composable
private fun CodeBoxes(value: String, change: (String) -> Unit) {
    BasicTextField(
        value, change, Modifier.fillMaxWidth(), singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
        ),
        decorationBox = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(6) { i ->
                    val shape = RoundedCornerShape(16.dp)
                    Box(
                        Modifier.weight(1f).height(64.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest, shape)
                            .then(if (i == value.length) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            value.getOrNull(i)?.toString().orEmpty(),
                            style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        },
    )
}

/** The host's note, with the first web link in it ready to open. */
@Composable
internal fun NoteCard(note: String) {
    val context = LocalContext.current
    val link = remember(note) { Regex("https?://\\S+").find(note)?.value }
    Surface(
        shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Note from host", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(note)
            if (link != null) TextButton({
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
            }) { Text("Open link", maxLines = 1) }
        }
    }
}
