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
import com.example.R
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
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

    val r = room
    var chatTab by remember { mutableStateOf(true) }
    var seen by remember(r) { mutableIntStateOf(0) }
    var picker by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    val flying = remember(r) { mutableStateListOf<Pair<Int, String>>() }
    LaunchedEffect(r?.reaction) { r?.reaction?.let { if (flying.size < 12) flying.add(it) } }
    LaunchedEffect(open, chatTab, r?.messages) { if (open && chatTab) seen = r?.messages?.size ?: 0 }

    BoxWithConstraints(Modifier.fillMaxSize().zIndex(9f)) {
        val landscape = maxWidth > maxHeight
        if (visible && !open) FilledTonalButton(
            onClick = { open = true },
            modifier = Modifier.align(Alignment.CenterEnd).padding(12.dp),
        ) {
            val unread = (r?.messages?.size ?: 0) > seen
            Text(if (r == null) "Watch together" else "${r.members.size + 1} · Chat" + if (unread) " •" else "")
        }

        flying.forEach { f -> key(f.first) { Flying(f.second) { flying.remove(f) } } }

        if (r != null && !r.over && !open) Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 140.dp),
            horizontalAlignment = Alignment.End,
        ) {
            if (picker) Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.padding(4.dp)) {
                    art.keys.chunked(4).forEach { row ->
                        Row {
                            row.forEach { k ->
                                IconButton(onClick = { r.react(k); picker = false }) {
                                    Image(painterResource(art.getValue(k)), k, Modifier.size(34.dp))
                                }
                            }
                        }
                    }
                }
            }
            if (visible || picker) FilledIconButton(onClick = { picker = !picker }) {
                Icon(painterResource(R.drawable.ic_wt_react), "React")
            }
        }

        if (open) Surface(
            modifier = Modifier
                .align(if (landscape) Alignment.CenterEnd else Alignment.BottomCenter)
                .imePadding().padding(10.dp)
                .then(if (landscape) Modifier.width(320.dp).fillMaxHeight()
                    else Modifier.fillMaxWidth().fillMaxHeight(0.65f)),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Watch together", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = { open = false }) { Icon(painterResource(R.drawable.ic_wt_close), "Close") }
                }
                if (r != null && !r.over) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(chatTab, { chatTab = true }, { Text("Chat") })
                    FilterChip(!chatTab, { chatTab = false }, { Text("People") })
                }
                if (r != null && !r.over && chatTab) {
                    Text(r.status, style = MaterialTheme.typography.bodySmall)
                    val list = rememberLazyListState()
                    LaunchedEffect(r.messages) { if (r.messages.isNotEmpty()) list.scrollToItem(r.messages.lastIndex) }
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list) {
                        items(r.messages) { (who, text) -> Text("$who: $text", Modifier.padding(vertical = 3.dp)) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(draft, { draft = it.take(300) }, Modifier.weight(1f),
                            placeholder = { Text("Message") }, singleLine = true)
                        IconButton(onClick = { r.chat(draft); draft = "" }) {
                            Icon(painterResource(R.drawable.ic_wt_send), "Send")
                        }
                    }
                } else Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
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
                                if (r != null) TextButton(onClick = { r.close(); room = null }) { Text("Leave") }
                }
            }
        }
    }
}

private val art = linkedMapOf(
    "Like" to R.drawable.react_like, "Love" to R.drawable.react_love,
    "Laugh" to R.drawable.react_laugh, "Wow" to R.drawable.react_wow,
    "Sad" to R.drawable.react_sad, "Thanks" to R.drawable.react_thanks,
    "Fire" to R.drawable.react_fire, "Clap" to R.drawable.react_clap,
)

@Composable
private fun BoxWithConstraintsScope.Flying(kind: String, done: () -> Unit) {
    val rise = remember { Animatable(0f) }
    val x = remember { (30..150).random() }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(2000)); done() }
    art[kind]?.let {
        Image(painterResource(it), kind, Modifier.align(Alignment.BottomEnd)
            .padding(end = x.dp, bottom = 150.dp)
            .offset(y = (-240 * rise.value).dp).alpha(1f - rise.value).size(40.dp))
    }
}
