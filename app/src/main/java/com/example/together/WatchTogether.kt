@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.together

import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import android.content.Intent
import android.os.SystemClock
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import java.util.zip.GZIPInputStream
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
import androidx.compose.ui.platform.LocalDensity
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
import com.example.share.qrPaper
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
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
    var creating by remember { mutableStateOf(false) }

    suspend fun enter(code: String, host: Boolean) {
        val uri = player.currentMediaItem?.localConfiguration?.uri
            ?: player.currentMediaItem?.requestMetadata?.mediaUri
        val duration = player.duration
        val id = uri?.let { withContext(Dispatchers.IO) { fileId(context, it, duration) } }
        if (id == null || duration <= 0) { error = "Could not read this video."; return }
        if (host) {
            if (creating) return
            Together.useChosen()
            if (!Together.chosenUnlocked) {
                android.widget.Toast.makeText(context.applicationContext, "Unlock your server in Settings, under Profile.", android.widget.Toast.LENGTH_LONG).show()
                return
            }
            creating = true
            val answer = Together.createRoom(code, ShareName.get(context))
            creating = false
            val problem = when (answer) {
                "ok" -> null
                "wrong" -> "The password changed. Enter it again in Settings, under Profile."
                "taken" -> "Could not create the room. Try again."
                else -> "Could not create the room. Check your connection."
            }
            if (problem != null) {
                if (answer == "wrong") {
                    Together.lock(context.applicationContext)
                    Together.passwordChanged = true
                } else {
                    android.widget.Toast.makeText(context.applicationContext, problem, android.widget.Toast.LENGTH_LONG).show()
                }
                return
            }
        }
        Together.room?.close()
        error = ""
        Together.room = WatchRoom(context.applicationContext, player, id, code, host, ShareName.get(context))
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
    var quick by remember(r) { mutableStateOf(false) }
    var draft by remember(r) { mutableStateOf("") }
    var picker by remember { mutableStateOf(false) }
    var toast by remember(r) { mutableStateOf<ChatMessage?>(null) }
    var toastShown by remember(r) { mutableStateOf(false) }
    val flying = remember(r) { mutableStateListOf<Pair<Int, String>>() }
    // This layer is rebuilt after pop-up, so whatever was already there is not new.
    val oldReaction = remember(r) { r?.reaction }
    val oldMessage = remember(r) { r?.incoming }
    LaunchedEffect(r?.reaction) {
        r?.reaction?.takeIf { it != oldReaction }?.let { if (flying.size < 8) flying.add(it) }
    }
    LaunchedEffect(r?.incoming) {
        val message = r?.incoming?.takeIf { it != oldMessage } ?: return@LaunchedEffect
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
        val density = LocalDensity.current
        val typing = WindowInsets.ime.getBottom(density) > 0
        val live = r != null && !r.over
        val docked = Together.panel && !landscape && live
        val size = player.videoSize
        val aspect = if (size.width > 0 && size.height > 0) size.width * size.pixelWidthHeightRatio / size.height else 16f / 9f
        val videoHeight = minOf(maxWidth / aspect, maxHeight * 0.4f)
        val top = with(density) { WindowInsets.statusBarsIgnoringVisibility.getTop(this).toDp() }
        val dockPx = with(density) { if (docked) (top + videoHeight).roundToPx() else 0 }
        SideEffect { Together.dockPx = dockPx }
        DisposableEffect(Unit) { onDispose { Together.dockPx = 0 } }
        val lift = if (docked) maxHeight - top - videoHeight + 8.dp else 184.dp
        LaunchedEffect(landscape, Together.panel) { if (!landscape || Together.panel) quick = false }

        flying.forEach { f ->
            key(f.first) {
                Floating(f.second, Modifier.align(Alignment.BottomEnd)
                    .padding(end = side + 24.dp + (f.first % 4 * 34).dp, bottom = lift)) { flying.remove(f) }
            }
        }

        if (r != null && !r.over && !docked && !quick) Column(
            Modifier.align(Alignment.BottomEnd).padding(end = side + 24.dp, bottom = 184.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AnimatedVisibility(
                toastShown && !quick && !(Together.panel && chatTab),
                enter = fadeIn() + slideInHorizontally { it / 2 },
                exit = fadeOut() + slideOutHorizontally { it / 2 },
            ) {
                toast?.let { m ->
                    Surface(
                        onClick = {
                            if (landscape && !Together.panel) quick = true else { Together.panel = true; chatTab = true }
                            toastShown = false
                        },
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
                ReactionBar { r.react(it); picker = false }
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
            val drag = remember { Animatable(0f) }
            LaunchedEffect(Unit) { drag.snapTo(0f) }
            val closeAt = with(LocalDensity.current) { 120.dp.toPx() }
            val frame = if (docked) {
                Modifier.padding(top = top + videoHeight)
                    .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility.union(WindowInsets.ime))
                    .fillMaxSize()
            } else {
                Modifier.systemBarsPadding().imePadding().padding(10.dp)
                    .graphicsLayer { if (landscape) translationX = drag.value else translationY = drag.value }
                    .then(if (landscape) Modifier.width(width - 20.dp).fillMaxHeight()
                        else Modifier.fillMaxWidth().fillMaxHeight(0.62f))
            }
            // Only the title pulls the card away, so scrolling messages never moves it.
            val handle = Modifier.draggable(
                rememberDraggableState { delta -> scope.launch { drag.snapTo((drag.value + delta).coerceAtLeast(0f)) } },
                if (landscape) Orientation.Horizontal else Orientation.Vertical,
                onDragStopped = { velocity ->
                    if (drag.value > closeAt || velocity > 1500f) Together.panel = false
                    else drag.animateTo(0f, spring(0.75f, Spring.StiffnessMediumLow))
                },
            )
            Surface(
                modifier = frame,
                shape = if (docked) RoundedCornerShape(0.dp) else RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!docked) Row(handle, verticalAlignment = Alignment.CenterVertically) {
                        Text("Watch together", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        IconButton(onClick = { Together.panel = false }) { Icon(painterResource(R.drawable.ic_wt_close), "Close") }
                    }
                    if (r != null && !r.over && !(docked && typing)) Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { Segmented("Room", "Chat", chatTab) { chatTab = it } }
                        if (docked) IconButton(onClick = { Together.panel = false }) { Icon(painterResource(R.drawable.ic_wt_close), "Close") }
                    }
                    when {
                        r == null -> {
                            Text("Each person plays their own copy of the video.")
                            Button(onClick = { scope.launch { enter(Together.newCode(), true) } }, Modifier.fillMaxWidth()) { Text("Start a room") }
                            OutlinedButton(onClick = { Together.panel = false; Together.askCode() }, Modifier.fillMaxWidth()) { Text("Join with a code") }
                            if (error.isNotEmpty()) Text(error)
                        }
                        chatTab && !r.over -> Chat(r, draft, { draft = it }, docked)
                        else -> RoomTab(r)
                    }
                }
            }
        }

        if (quick && r != null && !r.over) {
            // A tap anywhere outside closes it, without reaching the player underneath.
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { quick = false } })
            QuickReply(r, draft, { draft = it }, typing, { quick = false }) {
                quick = false; Together.panel = true; chatTab = true
            }
        }
    }
}

@Composable
private fun BoxScope.QuickReply(
    r: WatchRoom, draft: String, onDraft: (String) -> Unit, typing: Boolean,
    close: () -> Unit, openAll: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    // Hiding the keyboard goes back to watching.
    LaunchedEffect(typing) { if (typing) opened = true else if (opened) close() }
    BackHandler(onBack = close)
    fun send() { r.chat(draft); onDraft("") }
    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility.union(WindowInsets.ime))
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        r.messages.takeLast(3).forEach { m ->
            Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.6f), contentColor = Color.White) {
                Text(
                    "${if (m.mine) "You" else m.name}: ${m.text}", Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                draft, { onDraft(it.take(300)) }, Modifier.weight(1f).focusRequester(focus),
                placeholder = { Text("Message") }, singleLine = true, shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.Black.copy(alpha = 0.75f),
                    unfocusedContainerColor = Color.Black.copy(alpha = 0.75f),
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
            )
            FilledTonalIconButton(onClick = { send() }) { Icon(painterResource(R.drawable.ic_wt_send), "Send") }
            FilledTonalButton(onClick = openAll) { Text("All chat") }
            FilledTonalIconButton(onClick = close) { Icon(painterResource(R.drawable.ic_wt_close), "Close") }
        }
    }
}

@Composable
private fun ColumnScope.Chat(r: WatchRoom, draft: String, onDraft: (String) -> Unit, docked: Boolean) {
    var picking by remember { mutableStateOf(false) }
    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current)
    val list = rememberLazyListState()
    // Keyed on the last message, not the count, which stops changing at 100.
    LaunchedEffect(r.messages.lastOrNull()?.id, keyboard) {
        if (r.messages.isNotEmpty()) list.scrollToItem(r.messages.lastIndex)
    }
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
    fun send() { r.chat(draft); onDraft("") }
    if (docked && picking) ReactionBar { r.react(it); picking = false }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (docked) IconButton(onClick = { picking = !picking }) { Icon(painterResource(R.drawable.ic_wt_react), "React") }
        OutlinedTextField(
            draft, { onDraft(it.take(300)) }, Modifier.weight(1f), placeholder = { Text("Message") },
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
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(r.status, style = MaterialTheme.typography.bodySmall)
        if (!r.over) {
            val link = Together.link(r.code, r.server)
            val accent = MaterialTheme.colorScheme.primary.toArgb()
            val qr = remember(link, accent) { qrBitmap(link, accent).asImageBitmap() }
            Surface(shape = RoundedCornerShape(28.dp), color = Color(qrPaper(accent)), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(qr, "Room QR code", Modifier.size(220.dp))
                    Text(
                        r.code, style = MaterialTheme.typography.headlineMedium, letterSpacing = 6.sp,
                        color = Color(ColorUtils.blendARGB(accent, android.graphics.Color.BLACK, 0.55f)),
                    )
                }
            }
            Button(onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "Watch with me on Lumen: $link")
                context.startActivity(Intent.createChooser(send, "Share room"))
            }, Modifier.fillMaxWidth()) { Text("Share link") }
            if (r.host) OutlinedTextField(
                r.hostNote, { r.editNote(it) }, Modifier.fillMaxWidth(),
                label = { Text("Note for people joining (optional)") }, maxLines = 4, shape = RoundedCornerShape(18.dp),
            ) else if (r.hostNote.isNotBlank()) NoteCard(r.hostNote)
            if (r.note.isNotEmpty()) Text(r.note, style = MaterialTheme.typography.bodySmall)
            Person("You", if (r.host) "Host" else "")
            r.members.values.sortedBy { it.joined }.forEach { m ->
                val away = SystemClock.elapsedRealtime() - m.seen > 8000
                Person(m.name, if (away) "Reconnecting" else "", if (r.host) ({ r.remove(m.id) }) else null)
            }
            if (r.host) {
                Button(onClick = { r.start(); Together.panel = false }, Modifier.fillMaxWidth()) { Text("Start") }
                Text("Who can control")
                Segmented("Everyone", "Host only", r.hostOnly) { r.setControl(it) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Pause when someone leaves", Modifier.weight(1f))
                    Switch(r.pauseOnLeave, { r.pauseOnLeave = it })
                }
            }
            if (r.needsOffset) {
                Text("Offset: ${r.offsetMs / 1000} s")
                Slider(r.offsetMs / 1000f, { r.offsetMs = it.toLong() * 1000 }, valueRange = -30f..30f)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { Together.leave() }, Modifier.weight(1f)) { Text("Leave") }
            if (r.host && !r.over) Button(
                onClick = { r.end() }, Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                ),
            ) { Text("End room") }
        }
    }
}

/** Two choices with a thumb that springs across. */
@Composable
private fun Segmented(first: String, second: String, onSecond: Boolean, select: (Boolean) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val bias by animateFloatAsState(if (onSecond) 1f else -1f, spring(0.75f, Spring.StiffnessMediumLow), label = "thumb")
    Box(Modifier.fillMaxWidth().height(44.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape).padding(3.dp)) {
        Box(Modifier.fillMaxWidth(0.5f).fillMaxHeight().align(BiasAlignment(bias, 0f))
            .background(MaterialTheme.colorScheme.primary, CircleShape))
        Row(Modifier.fillMaxSize()) {
            listOf(first to false, second to true).forEach { (label, value) ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(CircleShape).selectable(onSecond == value, role = Role.Tab) {
                        if (onSecond != value) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        select(value)
                    },
                    Alignment.Center,
                ) {
                    Text(label, color = if (onSecond == value) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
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
    val context = LocalContext.current.applicationContext
    val json by produceState<String?>(null, kind) {
        value = withContext(Dispatchers.IO) {
            runCatching { GZIPInputStream(context.assets.open("react/$kind.tgs")).bufferedReader().use { it.readText() } }
                .recoverCatching { context.assets.open("react/$kind.json").bufferedReader().use { it.readText() } }
                .getOrNull()
        }
    }
    val loaded = json ?: run { Spacer(modifier); return }
    val composition by rememberLottieComposition(LottieCompositionSpec.JsonString(loaded), cacheKey = "react-$kind")
    LottieAnimation(composition, modifier = modifier, iterations = LottieConstants.IterateForever)
}

/** Press to enlarge, slide along to choose, lift to send. */
@Composable
private fun ReactionBar(send: (String) -> Unit) {
    var held by remember { mutableIntStateOf(-1) }
    val haptics = LocalHapticFeedback.current
    // The pill sits behind the row, so an enlarged emoji can rise above it.
    Box {
        Surface(
            Modifier.matchParentSize(), shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp,
        ) {}
        Row(
            Modifier.padding(horizontal = 6.dp, vertical = 4.dp).pointerInput(Unit) {
                awaitEachGesture {
                    fun at(x: Float, y: Float) = if (y < -size.height || y > size.height * 2f || x < 0f || x >= size.width) -1
                        else (x / size.width * reactions.size).toInt()
                    fun hold(index: Int) {
                        if (index != held && index >= 0) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        held = index
                    }
                    val down = awaitFirstDown()
                    hold(at(down.position.x, down.position.y))
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            // Another handler took the gesture: send nothing.
                            if (change.isConsumed) { held = -1; break }
                            change.consume()
                            if (!change.pressed) break
                            hold(at(change.position.x, change.position.y))
                        }
                        reactions.getOrNull(held)?.let(send)
                    } finally {
                        held = -1
                    }
                }
            },
        ) {
            reactions.forEachIndexed { index, kind ->
                val scale by animateFloatAsState(
                    if (held == index) 1.35f else 1f, spring(0.55f, Spring.StiffnessMedium), label = "held",
                )
                Box(
                    Modifier.padding(4.dp).graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationY = -(scale - 1f) * 28.dp.toPx()
                    }.semantics { role = Role.Button; contentDescription = kind; onClick { send(kind); true } },
                ) { Emoji(kind, Modifier.size(38.dp)) }
            }
        }
    }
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
        translationY = -90.dp.toPx() * rise.value
        this.alpha = alpha.value
    }.size(56.dp))
}
