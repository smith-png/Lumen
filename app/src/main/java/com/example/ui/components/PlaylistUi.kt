package com.example.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.ui.icons.Ph
import com.example.data.Playlists
import com.example.data.key
import com.example.model.MediaItem
import com.example.viewmodel.LumenViewModel
import com.example.viewmodel.PlaybackSession

object ItemActions {
    var selected by mutableStateOf(mapOf<String, MediaItem>())
        private set
    val selecting get() = selected.isNotEmpty()
    var pickingPlaylist by mutableStateOf(false)
    var files: FileActions? = null

    fun toggle(item: MediaItem) {
        val k = item.key()
        selected = if (k in selected) selected - k else selected + (k to item)
    }

    fun clear() {
        selected = emptyMap()
        pickingPlaylist = false
    }

    var showQueue by mutableStateOf(false)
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
private fun Small(icon: ImageVector, label: String, onClick: () -> Unit) =
    IconButton(onClick = onClick) { Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp)) }

internal fun <T> List<T>.moved(from: Int, to: Int): List<T> =
    if (to !in indices) this else toMutableList().also { it.add(to, it.removeAt(from)) }

@Composable
private fun NameField(label: String, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(name, { name = it }, Modifier.weight(1f), label = { Text(label) }, singleLine = true)
        PillAction("Save", { if (name.isNotBlank()) { onSave(name.trim()); name = "" } }, Modifier.padding(start = 8.dp))
    }
}

/** Favourites first, then the user's lists. Lists that already hold everything picked are left out. */
@Composable
private fun PlaylistPicker(keys: List<String>) {
    val context = LocalContext.current
    val names = (listOf("Favourites") + Playlists.all.keys).distinct()
        .filter { name -> !Playlists.all[name].orEmpty().containsAll(keys) }
    fun addTo(name: String) {
        Playlists.add(context, name, keys)
        ItemActions.clear()
    }
    AlertDialog(
        onDismissRequest = { ItemActions.pickingPlaylist = false },
        title = { Text("Add to playlist") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                names.forEach { name -> Line(name, { addTo(name) }) }
                Spacer(Modifier.height(8.dp))
                NameField("New playlist") { addTo(it) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton({ ItemActions.pickingPlaylist = false }) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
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

    val fileActions = rememberFileActions(session, viewModel)

    SideEffect { ItemActions.files = fileActions }

    if (ItemActions.pickingPlaylist && ItemActions.selecting) {
        PlaylistPicker(ItemActions.selected.keys.toList())
    }

    if (ItemActions.showQueue && session != null) {
        Sheet("Queue", { ItemActions.showQueue = false }) {
            session.queue.forEachIndexed { i, item ->
                val playing = i == session.currentIndex
                Line((if (playing) "\u25B6 " else "") + friendlyTitle(item.title), {}) {
                    Small(Ph.ArrowUp, "Move up") { viewModel.moveInQueue(i, i - 1) }
                    Small(Ph.ArrowDown, "Move down") { viewModel.moveInQueue(i, i + 1) }
                    if (!playing) Small(Ph.X, "Remove from queue") { viewModel.removeFromQueue(i) }
                }
            }
            NameField("Save queue as playlist") { name ->
                Playlists.set(context, name, session.queue.map { it.key() })
            }
        }
    }
}
