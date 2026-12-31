package com.example.together

import android.content.Intent
import android.os.SystemClock
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import com.airbnb.lottie.compose.*
import com.example.R
import com.example.share.ShareName
import com.example.share.qrBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val reactions = listOf("like", "love", "laugh", "wow", "sad", "thanks")

/** Room panel width beside the video in landscape, including its margins. */
fun panelWidth(screenWidthDp: Int): Dp = (screenWidthDp * 0.4f).coerceIn(260f, 340f).dp

@Composable
fun WatchTogether(player: Player?, visible: Boolean) {
    if (player == null || !Together.available) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val r = Together.room
    var error by remember { mutableStateOf("") }

    suspend fun enter(code: String, host: Boolean) {
        val uri = player.currentMediaItem?.localConfiguration?.uri
            ?: player.currentMediaItem?.requestMetadata?.mediaUri
        val duration = player.duration
        val id = uri?.let { withContext(Dispatchers.IO) { fileId(context, it, duration) } }
        if (id == null || duration <= 0) { error = "Could not read this video."; return }
        Together.room?.close()
        error = ""
        Together.room = WatchRoom(player, id, code, host, ShareName.get(context))
        Together.panel = true
    }

    // A room asked for from the library or a link opens once its video is ready.
    LaunchedEffect(player, Together.startFor, Together.joinWith) {
        val join = Together.joinWith
        val target = Together.startFor ?: join?.first ?: return@LaunchedEffect
        repeat(50) {
            if (player.currentMediaItem?.mediaId == target && player.duration > 0) {
                val host = Together.startFor != null
                if (host) player.pause() // the lobby: wait for friends, then Start
                enter(if (host) Together.newCode() else join!!.second, host)
                Together.startFor = null
                Together.joinWith = null
                return@LaunchedEffect
            }
            delay(200)
        }
        Together.startFor = null
        Together.joinWith = null
    }

    var chatTab by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf(false) }
    var toast by remember(r) { mutableStateOf<ChatMessage?>(null) }
    var toastShown by remember(r) { mutableStateOf(false) }
    val flying = remember(r) { mutableStateListOf<Pair<Int, String>>() }
    LaunchedEffect(r?.reaction) { r?.reaction?.let { if (flying.size < 8) flying.add(it) } }
    LaunchedEffect(r?.incoming) {
        val message = r?.incoming ?: return@LaunchedEffect
        if (Together.panel && chatTab) return@LaunchedEffect
        toast = message
        toastShown = true
        delay(4000)
        toastShown = false
    }

    BoxWithConstraints(Modifier.fillMaxSize().zIndex(9f)) {
        val landscape = maxWidth > maxHeight
        val width = panelWidth(maxWidth.value.toInt())
        val side = if (Together.panel && landscape) width else 0.dp

        flying.forEach { f ->
            key(f.first) {
                Floating(f.second, Modifier.align(Alignment.BottomEnd)
                    .padding(end = side + 24.dp + (f.first % 4 * 34).dp, bottom = 150.dp)) { flying.remove(f) }
            }
        }

        if (r != null && !r.over) Column(
            Modifier.align(Alignment.BottomEnd).padding(end = side + 16.dp, bottom = 150.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AnimatedVisibility(
                toastShown && !(Together.panel && chatTab),
                enter = fadeIn() + slideInHorizontally { it / 2 },
                exit = fadeOut() + slideOutHorizontally { it / 2 },
            ) {
                toast?.let { m ->
                    Surface(
                        onClick = { Together.panel = true; chatTab = true; toastShown = false },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                    ) {
                        Row(Modifier.padding(6.dp).padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(m.name)
                            Column(Modifier.padding(start = 8.dp).widthIn(max = 200.dp)) {
                                Text(m.name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                                Text(m.text, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(
                picker,
                enter = fadeIn() + scaleIn(spring(0.7f, Spring.StiffnessMediumLow), 0.6f),
                exit = fadeOut() + scaleOut(targetScale = 0.8f),
            ) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Row(Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                        reactions.forEach { kind ->
                            Box(Modifier.clickable { r.react(kind); picker = false }.padding(4.dp)) {
                                Emoji(kind, Modifier.size(38.dp))
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(visible || picker, enter = fadeIn(), exit = fadeOut()) {
                FilledTonalIconButton(onClick = { picker = !picker }) {
                    Icon(painterResource(R.drawable.ic_wt_react), "React")
                }
            }
        }

        AnimatedVisibility(
            Together.panel,
            modifier = Modifier.align(if (landscape) Alignment.CenterEnd else Alignment.BottomCenter),
            enter = fadeIn() + if (landscape) slideInHorizontally { it } else slideInVertically { it },
            exit = fadeOut() + if (landscape) slideOutHorizontally { it } else slideOutVertically { it },
        ) {
            Surface(
                modifier = Modifier.systemBarsPadding().imePadding().padding(10.dp)
                    .then(if (landscape) Modifier.width(width - 20.dp).fillMaxHeight()
                        else Modifier.fillMaxWidth().fillMaxHeight(0.62f)),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Watch together", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        IconButton(onClick = { Together.panel = false }) { Icon(painterResource(R.drawable.ic_wt_close), "Close") }
                    }
                    if (r != null && !r.over) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(!chatTab, { chatTab = false }, { Text("Room") }, shape = CircleShape)
                        FilterChip(chatTab, { chatTab = true }, { Text("Chat") }, shape = CircleShape)
                    }
                    when {
                        r == null -> {
                            Text("Each person plays their own copy of the video.")
                            Button(onClick = { scope.launch { enter(Together.newCode(), true) } }, Modifier.fillMaxWidth()) { Text("Start a room") }
                            OutlinedButton(onClick = { Together.panel = false; Together.joinCode = "" }, Modifier.fillMaxWidth()) { Text("Join with a code") }
                            if (error.isNotEmpty()) Text(error)
                        }
                        chatTab && !r.over -> Chat(r)
                        else -> RoomTab(r)
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.Chat(r: WatchRoom) {
    var draft by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    LaunchedEffect(r.messages.size) { if (r.messages.isNotEmpty()) list.animateScrollToItem(r.messages.lastIndex) }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(r.messages, key = { it.id }) { m ->
            Column(
                Modifier.fillMaxWidth().animateItem(),
                horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start,
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (m.mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.widthIn(max = 240.dp),
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        if (!m.mine) Text(m.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Text(m.text)
                    }
                }
            }
        }
    }
    fun send() { r.chat(draft); draft = "" }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            draft, { draft = it.take(300) }, Modifier.weight(1f), placeholder = { Text("Message") },
            singleLine = true, shape = CircleShape,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
        )
        IconButton(onClick = { send() }) { Icon(painterResource(R.drawable.ic_wt_send), "Send") }
    }
}

@Composable
private fun RoomTab(r: WatchRoom) {
    val context = LocalContext.current
    var showQr by remember { mutableStateOf(false) }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(r.status, style = MaterialTheme.typography.bodySmall)
        if (!r.over) {
            Text(r.code, style = MaterialTheme.typography.displaySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, "Watch with me on Lumen: ${Together.link(r.code)}")
                    context.startActivity(Intent.createChooser(send, "Share room"))
                }) { Text("Share link") }
                OutlinedButton(onClick = { showQr = !showQr }) { Text("QR") }
            }
            AnimatedVisibility(showQr) {
                val qr = remember(r.code) { qrBitmap(Together.link(r.code), 480).asImageBitmap() }
                Image(qr, "Room QR code", Modifier.size(180.dp))
            }
            if (r.note.isNotEmpty()) Text(r.note, style = MaterialTheme.typography.bodySmall)
            Person("You", if (r.host) "Host" else "")
            r.members.values.sortedBy { it.joined }.forEach { m ->
                val away = SystemClock.elapsedRealtime() - m.seen > 8000
                Person(m.name, if (away) "Reconnecting" else "", if (r.host) ({ r.remove(m.id) }) else null)
            }
            if (r.host) {
                Button(onClick = { r.start(); Together.panel = false }, Modifier.fillMaxWidth()) { Text("Start") }
                Text("Who can control")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!r.hostOnly, { r.setControl(false) }, { Text("Everyone") }, shape = CircleShape)
                    FilterChip(r.hostOnly, { r.setControl(true) }, { Text("Host only") }, shape = CircleShape)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Pause when someone leaves", Modifier.weight(1f))
                    Switch(r.pauseOnLeave, { r.pauseOnLeave = it })
                }
                TextButton(onClick = { r.end() }) { Text("End room", color = MaterialTheme.colorScheme.error) }
            }
            if (r.needsOffset) {
                Text("Offset: ${r.offsetMs / 1000} s")
                Slider(r.offsetMs / 1000f, { r.offsetMs = it.toLong() * 1000 }, valueRange = -30f..30f)
            }
        }
        TextButton(onClick = { Together.leave() }) { Text("Leave") }
    }
}

@Composable
private fun Avatar(name: String) {
    Box(Modifier.size(32.dp).background(MaterialTheme.colorScheme.primary, CircleShape), Alignment.Center) {
        Text(name.take(1).uppercase(), color = MaterialTheme.colorScheme.onPrimary)
    }
}

@Composable
private fun Person(name: String, detail: String, remove: (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(name)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(name)
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.labelSmall)
        }
        if (remove != null) TextButton(onClick = remove) { Text("Remove") }
    }
}

@Composable
private fun Emoji(kind: String, modifier: Modifier) {
    val composition by rememberLottieComposition(LottieCompositionSpec.Asset("react/$kind.json"))
    LottieAnimation(composition, modifier = modifier, iterations = LottieConstants.IterateForever)
}

/** Pops in, drifts up for three seconds, then fades. */
@Composable
private fun Floating(kind: String, modifier: Modifier, done: () -> Unit) {
    val scale = remember { Animatable(0.3f) }
    val rise = remember { Animatable(0f) }
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        launch { scale.animateTo(1f, spring(0.5f, Spring.StiffnessMediumLow)) }
        launch { rise.animateTo(1f, tween(3600, easing = LinearOutSlowInEasing)) }
        delay(3000)
        alpha.animateTo(0f, tween(600))
        done()
    }
    Emoji(kind, modifier.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        translationY = -160.dp.toPx() * rise.value
        this.alpha = alpha.value
    }.size(64.dp))
}
