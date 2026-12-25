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
    var target by mutableStateOf<MediaItem?>(null)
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

    ItemActions.target?.let { item ->
        val close = { ItemActions.target = null }
        Sheet(item.title, close) {
            Line("Play next", { viewModel.enqueue(item, next = true); close() })
            Line("Add to queue", { viewModel.enqueue(item, next = false); close() })
            if ("Favourites" !in Playlists.all.keys) {
                Line("Add to Favourites", { Playlists.add(context, "Favourites", listOf(item.key())); close() })
            }
            Line("Hide this folder", {
                com.example.data.Companions.hide(context, item.bucketId)
                viewModel.rescanLibrary()
                close()
            })
            Playlists.all.keys.forEach { name ->
                Line("Add to $name", { Playlists.add(context, name, listOf(item.key())); close() })
            }
            Line("Share", { fileActions.share(item); close() })
            Line("File info", { fileActions.info(item); close() })
            if (fileActions.canEdit) {
                Line("Rename", { fileActions.rename(item); close() })
                Line("Delete", { fileActions.delete(item); close() })
            }
            NameField("New playlist") { Playlists.add(context, it, listOf(item.key())); close() }
        }
    }

    if (ItemActions.showQueue && session != null) {
        Sheet("Queue", { ItemActions.showQueue = false }) {
            session.queue.forEachIndexed { i, item ->
                val playing = i == session.currentIndex
                Line((if (playing) "\u25B6 " else "") + item.title, {}) {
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
