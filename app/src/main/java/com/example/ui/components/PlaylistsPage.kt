package com.example.ui.components

import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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

/** Lets the header's + button reach the tab. */
object PlaylistTab {
    var creating by mutableStateOf(false)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlaylistsTabContent(
    viewModel: LumenViewModel,
    isTablet: Boolean,
    searchQuery: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var openName by rememberSaveable { mutableStateOf<String?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf(setOf<String>()) }
    val name = openName?.takeIf { it in Playlists.all }
    val marked = selected.filter { it in Playlists.all }.toSet()
    val bottom = 96.dp + LocalBottomBarInset.current
    val query = searchQuery.trim()

    BackHandler(enabled = name != null || marked.isNotEmpty()) {
        when {
            marked.isNotEmpty() -> selected = emptySet()
            picking -> picking = false
            else -> openName = null
        }
    }

    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        if (name != null && picking) {
            Picker(name, onDone = { picking = false })
        } else if (name != null) {
            val keys = Playlists.all[name].orEmpty()
            val found = keys.mapNotNull { ItemActions.known[it] }
            val shown = keys.filter { ItemActions.known[it]?.title.orEmpty().contains(query, true) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Action(Icons.AutoMirrored.Filled.ArrowBack, "Back") { openName = null }
                Text(
                    name,
                    Modifier.weight(1f).padding(start = 8.dp),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Action(Icons.Filled.Edit, "Rename") { renaming = name }
                Action(Icons.Filled.Delete, "Delete") { deleting = setOf(name) }
            }
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { viewModel.playQueue(found, 0) }, enabled = found.isNotEmpty()) { Text("Play all") }
                FilledTonalButton(
                    onClick = { viewModel.playQueue(found.shuffled(), 0) },
                    enabled = found.isNotEmpty(),
                ) { Text("Shuffle") }
                OutlinedButton(onClick = { picking = true }) { Text("Add") }
            }
            if (keys.isEmpty()) Empty("This playlist is empty.", "Add videos and songs") { picking = true }
            LazyColumn(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = bottom),
            ) {
                items(shown, key = { it }) { k ->
                    val i = keys.indexOf(k)
                    val item = ItemActions.known[k]
                    Entry(item?.title ?: "Missing file", item?.let { detail(it) }.orEmpty(), {
                        if (item != null) viewModel.playQueue(found, found.indexOf(item))
                    }) {
                        // Moving is off while searching, because hidden rows would be skipped over.
                        Action(Icons.Filled.KeyboardArrowUp, "Move up", query.isEmpty() && i > 0) {
                            Playlists.set(context, name, keys.moved(i, i - 1))
                        }
                        Action(Icons.Filled.KeyboardArrowDown, "Move down", query.isEmpty() && i < keys.size - 1) {
                            Playlists.set(context, name, keys.moved(i, i + 1))
                        }
                        Action(Icons.Filled.Close, "Remove") { Playlists.set(context, name, keys - k) }
                    }
                }
            }
        } else {
            val names = Playlists.all.keys.toList()
            val shown = names.filter { it.contains(query, true) }
            if (marked.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Action(Icons.Filled.Close, "Cancel selection") { selected = emptySet() }
                    Text("${marked.size}", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    if (marked.size == 1) {
                        val one = marked.first()
                        val i = names.indexOf(one)
                        Action(Icons.AutoMirrored.Filled.ArrowBack, "Move earlier", i > 0) {
                            Playlists.move(context, i, i - 1)
                        }
                        Action(Icons.AutoMirrored.Filled.ArrowForward, "Move later", i < names.size - 1) {
                            Playlists.move(context, i, i + 1)
                        }
                        Action(Icons.Filled.Edit, "Rename") { renaming = one }
                    }
                    Action(Icons.Filled.SelectAll, "Select all") { selected = marked + shown }
                    Action(Icons.Filled.Delete, "Delete selected") { deleting = marked }
                }
            }
            if (names.isEmpty()) {
                Empty("No playlists yet.", "New playlist") { PlaylistTab.creating = true }
            } else if (shown.isEmpty()) {
                Text("No playlist matches.", Modifier.padding(top = 24.dp))
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = if (isTablet) 216.dp else 164.dp),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(top = 8.dp, bottom = bottom),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                gridItems(shown, key = { it }) { n ->
                    val keys = Playlists.all[n].orEmpty()
                    val picked = n in marked
                    val toggle = { selected = if (picked) marked - n else marked + n }
                    Column(
                        Modifier.clip(MaterialTheme.shapes.large).combinedClickable(
                            onClick = {
                                if (marked.isEmpty()) {
                                    viewModel.setSearchExpanded(false) // or the list search would hide items
                                    openName = n
                                } else {
                                    toggle()
                                }
                                Unit
                            },
                            onLongClick = { toggle() },
                        ),
                    ) {
                        Cover(keys.firstNotNullOfOrNull { ItemActions.known[it] }, picked)
                        Text(
                            n,
                            Modifier.padding(top = 6.dp),
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (keys.size == 1) "1 item" else "${keys.size} items",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (PlaylistTab.creating) NameDialog("New playlist", "", { PlaylistTab.creating = false }) { new ->
        Playlists.create(context, new)
        selected = emptySet()
        picking = false
        openName = new
        true
    }
    renaming?.let { old ->
        NameDialog("Rename playlist", old, { renaming = null }) { new ->
            Playlists.rename(context, old, new).also {
                if (it) {
                    if (openName == old) openName = new
                    selected = emptySet()
                }
            }
        }
    }
    if (deleting.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { deleting = emptySet() },
            title = { Text(if (deleting.size == 1) "Delete ${deleting.first()}?" else "Delete ${deleting.size} playlists?") },
            text = { Text("Your files stay on the device.") },
            confirmButton = {
                TextButton(onClick = {
                    Playlists.deleteAll(context, deleting)
                    openName = null
                    selected = emptySet()
                    deleting = emptySet()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleting = emptySet() }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Cover(item: MediaItem?, picked: Boolean) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 10f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .then(if (picked) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (item != null) {
            MediaThumbnail(item, Modifier.fillMaxSize(), shape = shape)
        } else {
            Icon(Icons.AutoMirrored.Filled.QueueMusic, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (picked) {
            Icon(
                Icons.Filled.CheckCircle,
                "Selected",
                Modifier.align(Alignment.TopEnd).padding(8.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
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
    LazyColumn(
        Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 96.dp + LocalBottomBarInset.current),
    ) {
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
