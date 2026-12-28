package com.example.share

import androidx.compose.ui.platform.LocalConfiguration
import com.example.ui.components.AppMenuButton
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import com.example.ui.components.LumenDialog
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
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
        // Asked alongside, but a transfer works without it.
        if (Build.VERSION.SDK_INT >= 33) needed.add(Manifest.permission.POST_NOTIFICATIONS)
        if (needed.all { granted(context, it) }) {
            go(chosen)
        } else {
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

    var editing by remember { mutableStateOf<String?>(null) }
    var opened by remember { mutableStateOf<Long?>(null) }
    val picked = ShareState.picked
    val ready = session.phase == Phase.IDLE && picked.isNotEmpty()

    fun drop() {
        ShareState.release(context, ShareState.picked)
        ShareState.picked = emptyList()
    }

    fun back() {
        when {
            scanning -> scanning = false
            session.phase == Phase.DONE || session.phase == Phase.FAILED -> ShareState.session = Session()
            session.phase == Phase.STARTING || session.phase == Phase.SHOWING_CODE -> ShareService.cancel(context)
            ready -> drop()
            else -> onBack() // A running transfer continues in the background.
        }
    }
    BackHandler { back() }

    val title = when {
        scanning -> "Scan their code"
        ready -> "Ready to send"
        session.phase == Phase.SHOWING_CODE -> "Receive"
        session.phase == Phase.ASKING -> "Incoming files"
        session.phase == Phase.TRANSFER && session.sending -> "Sending to ${session.peer}"
        session.phase == Phase.TRANSFER -> "Receiving from ${session.peer}"
        session.phase == Phase.DONE -> "All done"
        else -> "Nearby Share"
    }

    val wifi = remember { context.applicationContext.getSystemService(android.net.wifi.WifiManager::class.java) }
    var wifiOn by remember { mutableStateOf(wifi.isWifiEnabled) }
    LaunchedEffect(Unit) {
        while (true) {
            wifiOn = wifi.isWifiEnabled
            kotlinx.coroutines.delay(2_000L)
        }
    }
    val wide = LocalConfiguration.current.screenWidthDp >= 840
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            if (session.phase == Phase.IDLE && !ready && !scanning) AppMenuButton()
            else IconButton({ back() }) { Icon(Ph.ArrowLeft, "Back") }
            Text(
                title, style = MaterialTheme.typography.headlineMedium, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp),
            )
        }
        Column(
            Modifier.widthIn(max = if (wide && session.phase == Phase.IDLE && !ready && !scanning) 960.dp else 480.dp).fillMaxWidth().padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when {
                scanning -> {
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
                        modifier = Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(28.dp)),
                    )
                    Note("Point at the code on the other device")
                    Quiet("Cancel") { scanning = false }
                }

                ready -> {
                    picked.forEach { file ->
                        FileCard(file.name, size(context, file.size)) {
                            IconButton({
                                ShareState.release(context, listOf(file))
                                ShareState.picked = ShareState.picked - file
                            }) { Icon(Ph.X, "Remove") }
                        }
                    }
                    Note("${files(picked.size)}, ${size(context, picked.sumOf { it.size })}")
                    Main("Scan their code") { start(Want.SEND) }
                    Quiet("Add more files") { pick.launch(arrayOf("*/*")) }
                    Quiet("Cancel") { drop() }
                }

                session.phase == Phase.IDLE -> {
                    val main: @Composable () -> Unit = {
                    FileCard(ShareName.get(context), if (wifiOn) "Others see this name. Wi-Fi is on" else "Wi-Fi is off. Turn it on to share", ShareName.get(context)) {
                        IconButton({ editing = ShareName.saved(context) }) { Icon(Ph.PencilSimple, "Change name") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Tile("Send", "Choose files", true, Modifier.weight(1f)) { pick.launch(arrayOf("*/*")) }
                        Tile("Receive", "Show my code", false, Modifier.weight(1f)) {
                            hotspot = false
                            start(Want.RECEIVE)
                        }
                    }
                    }
                    val recent: @Composable () -> Unit = {
                    if (history.isEmpty()) {
                        Note("Files you send and receive will show up here")
                    } else {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Recent", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            TextButton({
                                ShareHistory.clear(context)
                                history = emptyList()
                            }) { Text("Clear") }
                        }
                        history.forEach { entry ->
                            val label = (if (entry.sending) "Sent to " else "Received from ") + entry.peer +
                                if (entry.complete) "" else " (stopped)"
                            val detail = "${files(entry.count)}, ${size(context, entry.total)}, " +
                                DateUtils.getRelativeTimeSpanString(entry.time)
                            FileCard(label, detail, entry.peer) {
                                if (entry.files.isNotEmpty()) {
                                    TextButton({ opened = if (opened == entry.time) null else entry.time }) {
                                        Text(if (opened == entry.time) "Hide" else "Show")
                                    }
                                }
                            }
                            if (opened == entry.time) entry.files.forEach { OpenCard(context, it) }
                        }
                    }
                    }
                    if (wide) {
                        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) { main() }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) { recent() }
                        }
                    } else {
                        main()
                        recent()
                    }
                }

                session.phase == Phase.SHOWING_CODE -> {
                    val code = remember(session.code) { qrBitmap(session.code).asImageBitmap() }
                    Surface(shape = RoundedCornerShape(24.dp), color = Color.White) {
                        Image(code, "Pairing code", Modifier.widthIn(max = 300.dp).fillMaxWidth().aspectRatio(1f).padding(8.dp))
                    }
                    Text("On the other device, tap Send and scan this.", textAlign = TextAlign.Center)
                    Note("Once this is showing, you can switch apps or lock your phone.")
                    Note(listOf(ShareName.get(context), session.band).filter { it.isNotEmpty() }.joinToString(", "))
                    if (session.band != "Hotspot") {
                        Quiet("Can't connect? Use hotspot") { ShareService.receive(context, true) }
                    }
                    Quiet("Cancel") { ShareService.cancel(context) }
                }

                session.phase == Phase.ASKING -> {
                    Avatar(session.peer, 96.dp)
                    Text(
                        "${session.peer} wants to send ${files(session.count)}",
                        style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
                    )
                    Note("${size(context, session.total)} in total")
                    session.offered.take(20).forEach { (name, bytes) -> FileCard(name, size(context, bytes)) }
                    if (session.offered.size > 20) Note("and ${session.offered.size - 20} more")
                    Main("Accept") { ShareState.answer(true) }
                    Quiet("Decline") { ShareState.answer(false) }
                }

                session.phase == Phase.TRANSFER -> {
                    val part = if (session.total > 0) session.moved.toFloat() / session.total else 0f
                    val shown by animateFloatAsState(part, tween(500, easing = LinearEasing), label = "transfer")
                    TransferBar(shown)
                    Text("${(part * 100).toInt()}%", style = MaterialTheme.typography.headlineMedium)
                    val left = if (session.speed > 0) (session.total - session.moved) / session.speed else -1
                    Note("${size(context, session.moved)} of ${size(context, session.total)}")
                    Note(
                        listOfNotNull(
                            "%.1f MB/s".format(session.speed / 1_000_000.0),
                            session.band.ifEmpty { null },
                            if (left < 0) null else "%d:%02d left".format(left / 60, left % 60),
                        ).joinToString(", "),
                    )
                    if (session.current.isNotEmpty()) FileCard(session.current, "Now moving")
                    Quiet("Cancel") { ShareService.cancel(context) }
                }

                session.phase == Phase.DONE -> {
                    TransferBar(1f)
                    Text(
                        "${files(session.count)}, ${size(context, session.total)}",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Note(if (session.sending) "Sent to ${session.peer}" else "Received from ${session.peer}")
                    session.received.forEach { OpenCard(context, it) }
                    Main("Back to Nearby Share") { ShareState.session = Session() }
                }

                session.phase == Phase.FAILED -> {
                    Text(session.message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.error)
                    Main("Try again") { ShareState.session = Session() }
                }

                else -> {
                    CircularProgressIndicator()
                    Note(
                        when {
                            session.phase == Phase.AWAITING -> "Connected to ${session.peer}. Waiting for them to accept"
                            session.peer.isNotEmpty() && session.sending -> "Connecting to ${session.peer}"
                            session.peer.isNotEmpty() -> "Connected to ${session.peer}"
                            else -> "Starting"
                        },
                    )
                    Quiet("Cancel") { ShareService.cancel(context) }
                }
            }
            if (refused && session.phase == Phase.IDLE) {
                Text("Nearby Share needs those permissions", color = MaterialTheme.colorScheme.error)
                Quiet("Open app settings") {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        ),
                    )
                }
            }
        }
    }

    editing?.let { draft ->
        LumenDialog(
            title = "Your name",
            confirmLabel = "Save",
            onConfirm = {
                ShareName.set(context, draft.trim())
                editing = null
            },
            onDismiss = { editing = null },
        ) {
            OutlinedTextField(draft, { editing = it.take(40) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Main(label: String, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(label) }
}

@Composable
private fun Quiet(label: String, onClick: () -> Unit) {
    FilledTonalButton(onClick, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(label) }
}

@Composable
private fun Note(text: String) {
    Text(
        text, style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
    )
}

@Composable
private fun Avatar(name: String, side: Dp) {
    Box(
        Modifier.size(side).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().take(1).uppercase(),
            style = if (side > 48.dp) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

/** A rounded row for a person or a file, with an optional action at the end. */
@Composable
private fun FileCard(title: String, detail: String, person: String? = null, action: @Composable () -> Unit = {}) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (person != null) Avatar(person, 40.dp)
            Column(Modifier.weight(1f)) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                Text(detail, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            action()
        }
    }
}

@Composable
private fun OpenCard(context: Context, file: SharedFile) {
    FileCard(file.name, size(context, file.size)) { TextButton({ openFile(context, file) }) { Text("Open") } }
}

@Composable
private fun Tile(title: String, detail: String, strong: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = if (strong) scheme.primary else scheme.surfaceContainerHigh,
        contentColor = if (strong) scheme.onPrimary else scheme.onSurface,
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 28.dp)) {
            Icon(if (strong) Ph.ArrowUp else Ph.ArrowDown, null, Modifier.padding(bottom = 24.dp).size(36.dp))
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** A single rounded bar in the accent gradient, filling as a transfer moves. */
@Composable
private fun TransferBar(part: Float) {
    val accent = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.primaryContainer
    Canvas(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(14.dp)) {
        val corner = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = corner)
        val filled = size.width * part.coerceIn(0f, 1f)
        if (filled > 0f) {
            drawRoundRect(
                Brush.horizontalGradient(listOf(lerp(accent, Color.White, 0.45f), accent), endX = filled),
                size = Size(filled.coerceAtLeast(size.height), size.height),
                cornerRadius = corner,
            )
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
