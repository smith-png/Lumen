package com.example.share

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ui.icons.Ph

internal fun sharePermissions(camera: Boolean): List<String> = buildList {
    if (Build.VERSION.SDK_INT >= 33) {
        add(Manifest.permission.NEARBY_WIFI_DEVICES)
    } else {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
    }
    if (Build.VERSION.SDK_INT >= 37) add("android.permission.ACCESS_LOCAL_NETWORK")
    if (camera) add(Manifest.permission.CAMERA)
}

internal fun granted(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

private enum class Want { RECEIVE, SEND }

@RequiresApi(29)
@Composable
internal fun ShareScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val session = ShareState.session
    var name by remember { mutableStateOf(ShareName.saved(context)) }
    var scanning by remember { mutableStateOf(false) }
    var want by remember { mutableStateOf(Want.RECEIVE) }
    var refused by remember { mutableStateOf(false) }
    var hotspot by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(ShareHistory.list(context)) }
    LaunchedEffect(session.phase) { history = ShareHistory.list(context) }

    fun go(chosen: Want) {
        if (chosen == Want.RECEIVE) ShareService.receive(context, hotspot) else scanning = true
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refused = !sharePermissions(want == Want.SEND).all { p -> granted(context, p) }
        if (!refused) go(want)
    }

    fun start(chosen: Want) {
        want = chosen
        refused = false
        val needed = sharePermissions(chosen == Want.SEND).toMutableList()
        if (needed.all { granted(context, it) }) {
            go(chosen)
        } else {
            // Asked alongside, but a transfer works without it.
            if (Build.VERSION.SDK_INT >= 33) needed.add(Manifest.permission.POST_NOTIFICATIONS)
            ask.launch(needed.toTypedArray())
        }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        ShareState.add(context, it)
    }

    val view = LocalView.current
    DisposableEffect(session.active || scanning) {
        view.keepScreenOn = session.active || scanning
        onDispose { view.keepScreenOn = false }
    }

    fun back() {
        when {
            scanning -> scanning = false
            session.phase == Phase.DONE || session.phase == Phase.FAILED -> ShareState.session = Session()
            session.phase == Phase.STARTING || session.phase == Phase.SHOWING_CODE -> ShareService.cancel(context)
            else -> onBack() // A running transfer continues in the background.
        }
    }
    BackHandler { back() }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ back() }) { Icon(Ph.ArrowLeft, "Back") }
            Text("Nearby Share", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 8.dp))
        }
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when {
                scanning -> {
                    Text("Scan the code on the other device")
                    QrScanner(
                        accept = { text ->
                            val invite = Invite.decode(text)
                            if (invite != null) {
                                scanning = false
                                ShareService.send(context, text)
                            } else if (text.startsWith("{\"lumen\"") || text.contains("\"lumen\":")) {
                                scanning = false
                                Toast.makeText(context, "Update Lumen on both devices", Toast.LENGTH_LONG).show()
                            }
                            invite != null
                        },
                        modifier = Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(24.dp)),
                    )
                    TextButton({ scanning = false }) { Text("Cancel") }
                }

                session.phase == Phase.IDLE -> {
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it.take(40)
                            ShareName.set(context, name)
                        },
                        label = { Text("Your name") },
                        placeholder = { Text(ShareName.get(context)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button({
                        hotspot = false
                        start(Want.RECEIVE)
                    }, Modifier.fillMaxWidth()) { Text("Receive") }
                    HorizontalDivider()
                    OutlinedButton({ pick.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth()) { Text("Choose files") }
                    ShareState.picked.forEach { file ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(file.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(size(context, file.size), style = MaterialTheme.typography.labelMedium)
                            }
                            IconButton({
                                ShareState.release(context, listOf(file))
                                ShareState.picked = ShareState.picked - file
                            }) { Icon(Ph.X, "Remove") }
                        }
                    }
                    Button(
                        { start(Want.SEND) }, Modifier.fillMaxWidth(), enabled = ShareState.picked.isNotEmpty(),
                    ) {
                        val total = ShareState.picked.sumOf { it.size }
                        Text(if (ShareState.picked.isEmpty()) "Send" else "Send ${files(ShareState.picked.size)}, ${size(context, total)}")
                    }
                    if (refused) {
                        Text("Nearby Share needs those permissions", color = MaterialTheme.colorScheme.error)
                        TextButton({
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null),
                                ),
                            )
                        }) { Text("Open app settings") }
                    }
                    if (history.isNotEmpty()) {
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("History", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            TextButton({
                                ShareHistory.clear(context)
                                history = emptyList()
                            }) { Text("Clear") }
                        }
                        history.forEach { entry ->
                            Column(Modifier.fillMaxWidth()) {
                                Text(
                                    (if (entry.sending) "Sent to " else "Received from ") + entry.peer +
                                        if (entry.complete) "" else " (stopped)",
                                )
                                Text(
                                    "${files(entry.count)}, ${size(context, entry.total)}, " +
                                        DateUtils.getRelativeTimeSpanString(entry.time),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                                entry.files.forEach { file ->
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text(file.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        TextButton({ openFile(context, file) }) { Text("Open") }
                                    }
                                }
                            }
                        }
                    }
                }

                session.phase == Phase.SHOWING_CODE -> {
                    val code = remember(session.code) { qrBitmap(session.code).asImageBitmap() }
                    Text("On the other device, choose files and tap Send", textAlign = TextAlign.Center)
                    Image(code, "Pairing code", Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)))
                    Text("Receiving as ${ShareName.get(context)}")
                    if (session.band.isNotEmpty()) Text(session.band, style = MaterialTheme.typography.labelMedium)
                    if (session.band != "Hotspot") {
                        TextButton({ ShareService.receive(context, true) }) { Text("Can't connect? Use hotspot") }
                    }
                    TextButton({ ShareService.cancel(context) }) { Text("Cancel") }
                }

                session.phase == Phase.ASKING -> {
                    Text(session.peer, style = MaterialTheme.typography.headlineSmall)
                    Text("wants to send ${files(session.count)}, ${size(context, session.total)}")
                    Button({ ShareState.answer(true) }, Modifier.fillMaxWidth()) { Text("Accept") }
                    TextButton({ ShareState.answer(false) }) { Text("Decline") }
                }

                session.phase == Phase.TRANSFER -> {
                    Text(
                        if (session.sending) "Sending to ${session.peer}" else "Receiving from ${session.peer}",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    val part = if (session.total > 0) session.moved.toFloat() / session.total else 0f
                    LinearProgressIndicator(progress = { part }, modifier = Modifier.fillMaxWidth())
                    Text(session.current, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${size(context, session.moved)} of ${size(context, session.total)}")
                    val left = if (session.speed > 0) (session.total - session.moved) / session.speed else -1
                    Text(
                        listOfNotNull(
                            "%.1f MB/s".format(session.speed / 1_000_000.0),
                            session.band.ifEmpty { null },
                            if (left < 0) null else "%d:%02d left".format(left / 60, left % 60),
                        ).joinToString("  ·  "),
                    )
                    TextButton({ ShareService.cancel(context) }) { Text("Cancel") }
                }

                session.phase == Phase.DONE -> {
                    Text(
                        if (session.sending) "Sent to ${session.peer}" else "Received from ${session.peer}",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text("${files(session.count)}, ${size(context, session.total)}")
                    session.received.forEach { file ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(file.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            TextButton({ openFile(context, file) }) { Text("Open") }
                        }
                    }
                    Button({ ShareState.session = Session() }, Modifier.fillMaxWidth()) {
                        Text(if (session.sending) "Send more" else "Done")
                    }
                }

                session.phase == Phase.FAILED -> {
                    Text(session.message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.error)
                    Button({ ShareState.session = Session() }, Modifier.fillMaxWidth()) { Text("Try again") }
                }

                else -> {
                    CircularProgressIndicator()
                    Text(
                        when {
                            session.phase == Phase.AWAITING -> "Connected to ${session.peer}. Waiting for them to accept"
                            session.peer.isNotEmpty() && session.sending -> "Connecting to ${session.peer}"
                            session.peer.isNotEmpty() -> "Connected to ${session.peer}"
                            else -> "Starting"
                        },
                        textAlign = TextAlign.Center,
                    )
                    TextButton({ ShareService.cancel(context) }) { Text("Cancel") }
                }
            }
        }
    }
}

private fun size(context: Context, bytes: Long) = Formatter.formatShortFileSize(context, bytes)

private fun files(count: Int) = if (count == 1) "1 file" else "$count files"

private fun openFile(context: Context, file: SharedFile) {
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(file.uri, file.mime)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(view)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No app can open this file", Toast.LENGTH_SHORT).show()
    }
}
