package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Playlists
import com.example.data.key
import com.example.model.AudioItem
import com.example.model.MediaItem
import com.example.model.VideoItem
import com.example.viewmodel.LumenViewModel

@Composable
fun PlaylistsPage(viewModel: LumenViewModel) {
    val context = LocalContext.current
    var openName by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<String?>(null) }
    val name = openName?.takeIf { it in Playlists.all }
    val close = { ItemActions.showPlaylists = false }
    val back = {
        when {
            picking -> picking = false
            name != null -> openName = null
            else -> close()
        }
    }
    BackHandler { back() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().systemBarsPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxSize().padding(horizontal = 16.dp)) {
                if (name != null && picking) {
                    Picker(name, onDone = { picking = false })
                } else {
                    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Action(Icons.AutoMirrored.Filled.ArrowBack, "Back") { back() }
                        Text(
                            name ?: "Playlists",
                            Modifier.weight(1f).padding(start = 8.dp),
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (name == null) {
                            Action(Icons.Filled.Add, "New playlist") { creating = true }
                        } else {
                            Action(Icons.Filled.Edit, "Rename") { renaming = name }
                            Action(Icons.Filled.Delete, "Delete") { deleting = name }
                        }
                    }

                    if (name == null) {
                        if (Playlists.all.isEmpty()) Empty("No playlists yet.", "New playlist") { creating = true }
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(Playlists.all.keys.toList(), key = { _, n -> n }) { i, n ->
                                val count = Playlists.all[n]?.size ?: 0
                                Entry(n, if (count == 1) "1 item" else "$count items", { openName = n }) {
                                    Action(Icons.Filled.KeyboardArrowUp, "Move up", i > 0) { Playlists.move(context, i, i - 1) }
                                    Action(Icons.Filled.KeyboardArrowDown, "Move down", i < Playlists.all.size - 1) {
                                        Playlists.move(context, i, i + 1)
                                    }
                                }
                            }
                        }
                    } else {
                        val keys = Playlists.all[name].orEmpty()
                        val found = keys.mapNotNull { ItemActions.known[it] }
                        Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { viewModel.playQueue(found, 0); close() }, enabled = found.isNotEmpty()) {
                                Text("Play all")
                            }
                            FilledTonalButton(
                                onClick = { viewModel.playQueue(found.shuffled(), 0); close() },
                                enabled = found.isNotEmpty(),
                            ) { Text("Shuffle") }
                            OutlinedButton(onClick = { picking = true }) { Text("Add") }
                        }
                        if (keys.isEmpty()) Empty("This playlist is empty.", "Add videos and songs") { picking = true }
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(keys, key = { _, k -> k }) { i, k ->
                                val item = ItemActions.known[k]
                                Entry(item?.title ?: "Missing file", item?.let { detail(it) }.orEmpty(), {
                                    if (item != null) { viewModel.playQueue(found, found.indexOf(item)); close() }
                                }) {
                                    Action(Icons.Filled.KeyboardArrowUp, "Move up", i > 0) {
                                        Playlists.set(context, name, keys.moved(i, i - 1))
                                    }
                                    Action(Icons.Filled.KeyboardArrowDown, "Move down", i < keys.size - 1) {
                                        Playlists.set(context, name, keys.moved(i, i + 1))
                                    }
                                    Action(Icons.Filled.Close, "Remove") { Playlists.set(context, name, keys - k) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (creating) NameDialog("New playlist", "", { creating = false }) { new ->
        Playlists.create(context, new)
        openName = new
        true
    }
    renaming?.let { old ->
        NameDialog("Rename playlist", old, { renaming = null }) { new ->
            Playlists.rename(context, old, new).also { if (it) openName = new }
        }
    }
    deleting?.let { target ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete $target?") },
            text = { Text("Your files stay on the device.") },
            confirmButton = {
                TextButton(onClick = { Playlists.delete(context, target); openName = null; deleting = null }) {
                    Text("Delete")
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

private fun detail(item: MediaItem) = when (item) {
    is AudioItem -> "${item.artist} • ${item.formattedDuration}"
    is VideoItem -> "${item.bucketName} • ${item.formattedDuration}"
}

/** Search both videos and songs and tick several to add. */
@Composable
private fun ColumnScope.Picker(name: String, onDone: () -> Unit) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(0) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    val existing = Playlists.all[name].orEmpty().toSet()
    val shown = ItemActions.known.values
        .filter { it.key() !in existing }
        .filter { filter == 0 || (filter == 1 && it is VideoItem) || (filter == 2 && it is AudioItem) }
        .filter { it.title.contains(query.trim(), true) || detail(it).contains(query.trim(), true) }
        .sortedBy { it.title.lowercase() }

    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Action(Icons.Filled.Close, "Cancel") { onDone() }
        Text("Add to $name", Modifier.weight(1f).padding(horizontal = 8.dp),
            style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Button(
            onClick = { Playlists.add(context, name, selected.toList()); onDone() },
            enabled = selected.isNotEmpty(),
        ) { Text(if (selected.isEmpty()) "Add" else "Add ${selected.size}") }
    }
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("Search videos and songs") },
        leadingIcon = { Icon(Icons.Filled.Search, null) },
        singleLine = true,
        shape = MaterialTheme.shapes.extraLarge,
    )
    Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("All", "Videos", "Songs").forEachIndexed { i, label ->
            FilterChip(selected = filter == i, onClick = { filter = i }, label = { Text(label) })
        }
    }
    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(shown, key = { it.key() }) { item ->
            val k = item.key()
            val toggle = { selected = if (k in selected) selected - k else selected + k }
            Entry(item.title, detail(item), toggle) {
                Checkbox(checked = k in selected, onCheckedChange = { toggle() })
            }
        }
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) { Icon(icon, contentDescription = label) }
}

@Composable
private fun Entry(title: String, subtitle: String, onClick: () -> Unit, actions: @Composable RowScope.() -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.clickable(onClick = onClick).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotEmpty()) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            actions()
        }
    }
}

@Composable
private fun Empty(message: String, action: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = onClick) { Text(action) }
    }
}

/** onSave returns false when the name is already taken. */
@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Boolean) {
    var value by remember { mutableStateOf(initial) }
    var taken by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it; taken = false },
                singleLine = true,
                isError = taken,
                supportingText = { if (taken) Text("That name is already used.") },
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (onSave(value.trim())) onDismiss() else taken = true },
                enabled = value.isNotBlank(),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
