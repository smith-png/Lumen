package com.example.share

import com.example.ui.components.drawLineBar
import com.example.ui.components.lineBarColors
import com.example.ui.components.PageHeader
import androidx.compose.ui.platform.LocalConfiguration
import com.example.ui.components.AppMenuButton
import com.example.ui.components.LumenDialog
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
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

private enum class Want { RECEIVE, SEND, BROWSER, BROWSER_SEND }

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
        when (chosen) {
            Want.RECEIVE -> ShareService.receive(context, hotspot)
            Want.BROWSER -> ShareService.receiveFromBrowser(context)
            Want.SEND -> scanning = true
            Want.BROWSER_SEND -> ShareService.sendToBrowser(context)
        }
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
        session.phase == Phase.SHOWING_CODE -> if (session.sending) "Send to iPhone" else "Receive"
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
    val home = session.phase == Phase.IDLE && !ready && !scanning
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        PageHeader(title, back = if (home) null else ({ back() }))
        val area = Modifier.weight(1f).fillMaxWidth()
        when {
            scanning -> Panes(wide, area, left = {
                Box(Modifier.widthIn(max = 420.dp)) {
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
                    val corner = MaterialTheme.colorScheme.primary
                    Canvas(Modifier.matchParentSize().padding(48.dp)) {
                        val arm = 40.dp.toPx()
                        for (x in listOf(0f, size.width)) for (y in listOf(0f, size.height)) {
                            val dx = if (x == 0f) arm else -arm
                            val dy = if (y == 0f) arm else -arm
                            drawLine(corner, Offset(x, y), Offset(x + dx, y), 6.dp.toPx(), StrokeCap.Round)
                            drawLine(corner, Offset(x, y), Offset(x, y + dy), 6.dp.toPx(), StrokeCap.Round)
                        }
                    }
                }
            }, right = {
                Note("1. On the other device, tap Receive")
                Note("2. Point the camera at its code")
                picked.forEach { FileRow(it.name, size(context, it.size)) }
            }, foot = { Quiet("Cancel") { scanning = false } })

            ready -> Panes(wide, area, left = {
                Text(files(picked.size), style = MaterialTheme.typography.headlineMedium)
                Note("${size(context, picked.sumOf { it.size })} in total")
            }, right = {
                picked.forEach { file ->
                    FileRow(file.name, size(context, file.size)) {
                        IconButton({
                            ShareState.release(context, listOf(file))
                            ShareState.picked = ShareState.picked - file
                        }) { Icon(Ph.X, "Remove") }
                    }
                }
            }, foot = {
                Main("Scan their code") { start(Want.SEND) }
                Quiet("Send to iPhone") { start(Want.BROWSER_SEND) }
                Quiet("Add more files") { pick.launch(arrayOf("*/*")) }
            })

            session.phase == Phase.IDLE -> Panes(wide, area, left = {
                val ring = MaterialTheme.colorScheme.primary
                Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(ring.copy(alpha = 0.2f), size.minDimension / 2 - 2.dp.toPx(), style = Stroke(2.dp.toPx()))
                        drawCircle(ring.copy(alpha = 0.45f), size.minDimension * 0.37f, style = Stroke(2.dp.toPx()))
                    }
                    Avatar(ShareName.get(context), 96.dp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ShareName.get(context), style = MaterialTheme.typography.headlineSmall)
                    IconButton({ editing = ShareName.saved(context) }) { Icon(Ph.PencilSimple, "Change name") }
                }
                Note(if (wifiOn) "Others see this name. Wi-Fi is on" else "Wi-Fi is off. Turn it on to share")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Tile("Send", "Choose files", true, Modifier.weight(1f)) { pick.launch(arrayOf("*/*")) }
                    Tile("Receive", "Show my code", false, Modifier.weight(1f)) {
                        hotspot = false
                        start(Want.RECEIVE)
                    }
                }
                Quiet("Receive from iPhone") { start(Want.BROWSER) }
            }, right = {
                if (history.isEmpty()) {
                    Note("Files you send and receive will show up here")
                } else {
                    TextButton({
                        ShareHistory.clear(context)
                        history = emptyList()
                    }, Modifier.align(Alignment.End)) { Text("Clear history") }
                    history.groupBy {
                        if (DateUtils.isToday(it.time)) "Today"
                        else DateUtils.formatDateTime(context, it.time, DateUtils.FORMAT_SHOW_DATE)
                    }.forEach { (day, entries) ->
                        Text(day, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium)
                        entries.forEach { entry ->
                            val label = (if (entry.sending) "Sent to " else "Received from ") + entry.peer +
                                if (entry.complete) "" else " (stopped)"
                            FileCard(label, "${files(entry.count)}, ${size(context, entry.total)}", entry.peer) {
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
            })

            session.phase == Phase.SHOWING_CODE -> Panes(wide, area, left = {
                // With Lumen's hotspot the iPhone joins first, then opens the page. One code at a time.
                var joined by remember(session.code) { mutableStateOf(false) }
                val joining = session.wifiCode.isNotEmpty() && !joined
                val shownCode = if (joining) session.wifiCode else session.code
                val accent = MaterialTheme.colorScheme.primary.toArgb()
                val code = remember(shownCode, accent) { qrBitmap(shownCode, accent).asImageBitmap() }
                Surface(shape = RoundedCornerShape(32.dp), color = Color(qrPaper(accent))) {
                    Image(code, "Pairing code", Modifier.widthIn(max = 340.dp).fillMaxWidth().aspectRatio(1f).padding(12.dp))
                }
                if (session.wifiCode.isNotEmpty()) {
                    Text(
                        if (joining) "Step 1: scan to join Lumen's Wi-Fi" else "Step 2: scan to open the page",
                        style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                    )
                    if (joining) Note("${session.wifiName}\nPassword: ${session.wifiPassword}")
                    TextButton({ joined = !joined }) { Text(if (joining) "Joined, show step 2" else "Back to step 1") }
                }
            }, right = {
                if (session.band == WEB_PEER) {
                    Text("Scan with the iPhone camera and open in Safari.", textAlign = TextAlign.Center)
                    if (session.wifiCode.isEmpty()) {
                        androidx.compose.foundation.text.selection.SelectionContainer { Note(session.code) }
                        Note("Both devices must be on the same Wi-Fi or hotspot. Keep Safari open during the transfer.")
                    } else {
                        androidx.compose.foundation.text.selection.SelectionContainer { Note(session.code) }
                        Note("If the iPhone says there is no internet, stay connected. Keep Safari open.")
                    }
                } else {
                    FileCard(ShareName.get(context), session.band.ifEmpty { "Ready to receive" }, ShareName.get(context))
                    Text("On the other device, tap Send and scan this.", textAlign = TextAlign.Center)
                    Note("Once this is showing, you can switch apps or lock your phone.")
                }
            }, foot = {
                if (session.band == WEB_PEER && session.wifiCode.isEmpty()) {
                    Quiet("No shared Wi-Fi? Use hotspot") {
                        if (session.sending) ShareService.sendToBrowser(context, true)
                        else ShareService.receiveFromBrowser(context, true)
                    }
                }
                if (session.band != "Hotspot" && session.band != WEB_PEER) Quiet("Can't connect? Use hotspot") { ShareService.receive(context, true) }
                Quiet("Cancel") { ShareService.cancel(context) }
            })

            session.phase == Phase.ASKING -> Panes(wide, area, left = {
                Avatar(session.peer, 96.dp)
                Text("${session.peer} wants to send ${files(session.count)}", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Note("${size(context, session.total)} in total")
            }, right = {
                session.offered.take(50).forEach { (name, bytes) -> FileRow(name, size(context, bytes)) }
                if (session.offered.size > 50) Note("and ${session.offered.size - 50} more")
            }, foot = {
                Main("Accept") { ShareState.answer(true) }
                Quiet("Decline") { ShareState.answer(false) }
            })

            session.phase == Phase.TRANSFER -> Panes(wide, area, left = {
                val part = if (session.total > 0) session.moved.toFloat() / session.total else 0f
                val shown by animateFloatAsState(part, tween(500, easing = LinearEasing), label = "transfer")
                Text("${(part * 100).toInt()}%", style = MaterialTheme.typography.displayMedium)
                TransferBar(shown)
                val left = if (session.speed > 0) (session.total - session.moved) / session.speed else -1
                Note("${size(context, session.moved)} of ${size(context, session.total)}")
                Note(listOfNotNull(
                    "%.1f MB/s".format(session.speed / 1_000_000.0),
                    session.band.ifEmpty { null },
                    if (left < 0) null else "%d:%02d left".format(left / 60, left % 60),
                ).joinToString(", "))
            }, right = {
                // Files move one at a time in this order, so bytes moved gives each one's status.
                var before = 0L
                val rows = session.offered.mapIndexed { index, (name, bytes) ->
                    // A browser downloads in any order.
                    if (session.sending && session.band == WEB_PEER) {
                        return@mapIndexed name to if (index in session.delivered) "Done" else "Waiting"
                    }
                    val done = session.moved - before
                    before += bytes
                    name to when {
                        done >= bytes -> "Done"
                        done > 0 -> "${done * 100 / bytes}%"
                        else -> "Waiting"
                    }
                }
                val first = (rows.indexOfFirst { it.second != "Done" } - 2).coerceAtLeast(0)
                rows.drop(first).take(50).forEach { (name, state) -> FileRow(name, state) }
            }, foot = {
                if (session.sending && session.band == WEB_PEER && session.delivered.size == session.count) {
                    Main("Done") { ShareState.answer(true) }
                }
                Quiet("Cancel") { ShareService.cancel(context) }
            })

            session.phase == Phase.DONE -> Panes(wide, area, left = {
                Icon(Ph.Check, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
                Text("${files(session.count)}, ${size(context, session.total)}", style = MaterialTheme.typography.titleLarge)
                Note(if (session.sending) "Sent to ${session.peer}" else "Received from ${session.peer}")
            }, right = {
                session.received.forEach { OpenCard(context, it) }
                if (session.received.isEmpty()) session.offered.forEach { (name, bytes) -> FileRow(name, size(context, bytes)) }
            }, foot = { Main("Back to Nearby Share") { ShareState.session = Session() } })

            session.phase == Phase.FAILED -> Panes(wide, area, left = {
                Icon(Ph.WarningCircle, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.error)
                Text(session.message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.error)
            }, foot = {
                Main("Retry") {
                    val receiving = !session.sending
                    val browser = session.band == WEB_PEER
                    ShareState.session = Session()
                    if (receiving) start(if (browser) Want.BROWSER else Want.RECEIVE)
                }
                Quiet("Back") { ShareState.session = Session() }
            })

            else -> Panes(wide, area, left = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(ShareName.get(context), 72.dp)
                    LinearProgressIndicator(Modifier.width(96.dp))
                    Avatar(session.peer.ifEmpty { "?" }, 72.dp)
                }
                Note(when {
                    session.phase == Phase.AWAITING -> "Connected to ${session.peer}. Waiting for them to accept"
                    session.peer.isNotEmpty() && session.sending -> "Connecting to ${session.peer}"
                    session.peer.isNotEmpty() -> "Connected to ${session.peer}"
                    else -> "Starting"
                })
            }, foot = { Quiet("Cancel") { ShareService.cancel(context) } })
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

/** Two full-height panes on a tablet, one column on a phone, with actions kept at the bottom. */
@Composable
private fun Panes(
    wide: Boolean,
    modifier: Modifier,
    left: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
    right: (@Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit)? = null,
    foot: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {},
) {
    val gap = Arrangement.spacedBy(14.dp)
    val centre = Alignment.CenterHorizontally
    if (wide) {
        Row(modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = centre, verticalArrangement = gap) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = centre, verticalArrangement = gap, content = left)
                foot()
            }
            if (right != null) Surface(Modifier.weight(1f).fillMaxHeight(), RoundedCornerShape(24.dp), MaterialTheme.colorScheme.surfaceContainerLowest) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = centre, verticalArrangement = gap, content = right)
            }
        }
    } else {
        Column(modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp), horizontalAlignment = centre, verticalArrangement = gap) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = centre, verticalArrangement = gap) {
                left()
                right?.invoke(this)
            }
            foot()
        }
    }
}

/** A file with its type shown as a short badge. */
@Composable
private fun FileRow(name: String, detail: String, action: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            Text(name.substringAfterLast('.', "file").take(4).uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Column(Modifier.weight(1f)) {
            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        action()
    }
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

/** The same thin gradient line as the player's seek bar. */
@Composable
private fun TransferBar(part: Float) {
    val colors = lineBarColors()
    Canvas(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(30.dp)) { drawLineBar(part, colors) }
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
