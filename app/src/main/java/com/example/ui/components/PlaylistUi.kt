package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Playlists
import com.example.data.key
import com.example.model.MediaItem
import com.example.viewmodel.LumenViewModel
import com.example.viewmodel.PlaybackSession

object ItemActions {
    var target by mutableStateOf<MediaItem?>(null)
    var showQueue by mutableStateOf(false)
    var showPlaylists by mutableStateOf(false)
    val known = mutableMapOf<String, MediaItem>() // survives search filtering
}

@Composable
private fun Line(title: String, onClick: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.padding(top = 8.dp).fillMaxWidth().clip(MaterialTheme.shapes.large)
        .background(MaterialTheme.colorScheme.surfaceContainer)
        .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).padding(vertical = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }
}

@Composable
private fun Small(label: String, onClick: () -> Unit) = TextButton(onClick = onClick) { Text(label) }

private fun <T> List<T>.moved(from: Int, to: Int): List<T> =
    if (to !in indices) this else toMutableList().also { it.add(to, it.removeAt(from)) }

@Composable
private fun NameField(label: String, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(name, { name = it }, Modifier.weight(1f), label = { Text(label) }, singleLine = true)
        Small("Save") { if (name.isNotBlank()) { onSave(name.trim()); name = "" } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable
fun PlaylistUi(items: List<MediaItem>, session: PlaybackSession?, viewModel: LumenViewModel) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { Playlists.load(context) }
    items.forEach { ItemActions.known[it.key()] = it }

    ItemActions.target?.let { item ->
        val close = { ItemActions.target = null }
        Sheet(item.title, close) {
            Line("Play next", { viewModel.enqueue(item, next = true); close() })
            Line("Add to queue", { viewModel.enqueue(item, next = false); close() })
            Playlists.all.keys.forEach { name ->
                Line("Add to $name", { Playlists.add(context, name, listOf(item.key())); close() })
            }
            NameField("New playlist") { Playlists.add(context, it, listOf(item.key())); close() }
        }
    }

    if (ItemActions.showQueue && session != null) {
        Sheet("Queue", { ItemActions.showQueue = false }) {
            session.queue.forEachIndexed { i, item ->
                val playing = i == session.currentIndex
                Line((if (playing) "\u25B6 " else "") + item.title, {}) {
                    Small("\u2191") { viewModel.moveInQueue(i, i - 1) }
                    Small("\u2193") { viewModel.moveInQueue(i, i + 1) }
                    if (!playing) Small("\u2715") { viewModel.removeFromQueue(i) }
                }
            }
            NameField("Save queue as playlist") { name ->
                Playlists.set(context, name, session.queue.map { it.key() })
            }
        }
    }

    if (ItemActions.showPlaylists) {
        var openName by remember { mutableStateOf<String?>(null) }
        val close = { ItemActions.showPlaylists = false }
        val name = openName?.takeIf { it in Playlists.all }
        Sheet(name ?: "Playlists", close) {
            if (name == null) {
                if (Playlists.all.isEmpty()) Text("Long-press a video or song to start a playlist.")
                Playlists.all.forEach { (n, keys) -> Line("$n (${keys.size})", { openName = n }) }
            } else {
                val keys = Playlists.all.getValue(name)
                val found = keys.mapNotNull { ItemActions.known[it] }
                Row {
                    Small("Back") { openName = null }
                    Small("Play all") { viewModel.playQueue(found, 0); close() }
                    Small("Shuffle") { viewModel.playQueue(found.shuffled(), 0); close() }
                    Small("Delete") { Playlists.delete(context, name); openName = null }
                }
                keys.forEachIndexed { i, key ->
                    val item = ItemActions.known[key]
                    Line(item?.title ?: "Missing file", {
                        if (item != null) { viewModel.playQueue(found, found.indexOf(item)); close() }
                    }) {
                        Small("\u2191") { Playlists.set(context, name, keys.moved(i, i - 1)) }
                        Small("\u2193") { Playlists.set(context, name, keys.moved(i, i + 1)) }
                        Small("\u2715") { Playlists.set(context, name, keys - key) }
                    }
                }
            }
        }
    }
}
