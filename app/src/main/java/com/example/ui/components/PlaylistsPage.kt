package com.example.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.graphics.Color
import com.example.ui.icons.Ph
import androidx.compose.foundation.lazy.grid.items as gridItems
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
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = Color.Transparent,
            ) {
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Action(Ph.ArrowLeft, "Back") { openName = null }
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (keys.size == 1) "1 item" else "${keys.size} items",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    LayoutButton("playlist")
                    Action(Ph.PencilSimple, "Rename") { renaming = name }
                    Action(Ph.Trash, "Delete") { deleting = setOf(name) }
                }
            }
            Row(Modifier.padding(top = 10.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillAction("Play all", { viewModel.playQueue(found, 0) }, primary = true, enabled = found.isNotEmpty())
                PillAction("Shuffle", { viewModel.playQueue(found.shuffled(), 0) }, enabled = found.isNotEmpty())
                PillAction("Add", { picking = true })
            }
            if (keys.isEmpty()) Empty("This playlist is empty.", "Add videos and songs") { picking = true }
            val layout = rememberLayout("playlist")
            LazyVerticalGrid(
                columns = layout.cells(isTablet),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = bottom),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(if (layout == LibraryLayout.LIST) 0.dp else 16.dp),
            ) {
                gridItems(shown, key = { it }) { k ->
                    val i = keys.indexOf(k)
                    val item = ItemActions.known[k]
                    val title = item?.title ?: "Missing file"
                    val info = item?.let { detail(it) }.orEmpty()
                    val play = { if (item != null) viewModel.playQueue(found, found.indexOf(item)) }
                    // Moving is off while searching, because hidden rows would be skipped over.
                    val controls: @Composable () -> Unit = {
                        Action(Ph.CaretUp, "Move up", query.isEmpty() && i > 0) {
                            Playlists.set(context, name, keys.moved(i, i - 1))
                        }
                        Action(Ph.CaretDown, "Move down", query.isEmpty() && i < keys.size - 1) {
                            Playlists.set(context, name, keys.moved(i, i + 1))
                        }
                        Action(Ph.X, "Remove") { Playlists.set(context, name, keys - k) }
                    }
                    if (layout == LibraryLayout.LIST) {
                        Entry(item, title, info, play) { controls() }
                    } else {
                        Column {
                            Box(Modifier.clip(RoundedCornerShape(20.dp)).clickable { play() }) { Cover(item, false) }
                            Text(
                                title,
                                Modifier.padding(start = 2.dp, top = 8.dp),
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                info,
                                Modifier.padding(horizontal = 2.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row { controls() }
                        }
                    }
                }
            }
        } else {
            val names = Playlists.all.keys.toList()
            val shown = names.filter { it.contains(query, true) }
            if (marked.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Action(Ph.X, "Cancel selection") { selected = emptySet() }
                    Text("${marked.size}", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    if (marked.size == 1) {
                        val one = marked.first()
                        val i = names.indexOf(one)
                        Action(Ph.ArrowLeft, "Move earlier", i > 0) {
                            Playlists.move(context, i, i - 1)
                        }
                        Action(Ph.ArrowRight, "Move later", i < names.size - 1) {
                            Playlists.move(context, i, i + 1)
                        }
                        Action(Ph.PencilSimple, "Rename") { renaming = one }
                    }
                    Action(Ph.SelectionAll, "Select all") { selected = marked + shown }
                    Action(Ph.Trash, "Delete selected") { deleting = marked }
                }
            }
            if (names.isEmpty()) {
                Empty("No playlists yet.", "New playlist") { PlaylistTab.creating = true }
            } else if (shown.isEmpty()) {
                Text("No playlist matches.", Modifier.padding(top = 24.dp))
            }
            val layout = rememberLayout("playlists")
            if (names.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { LayoutButton("playlists") }
            }
            LazyVerticalGrid(
                columns = layout.cells(isTablet),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(top = 8.dp, bottom = bottom),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                gridItems(shown, key = { it }) { n ->
                    val keys = Playlists.all[n].orEmpty()
                    val picked = n in marked
                    val toggle = { selected = if (picked) marked - n else marked + n }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                            .combinedClickable(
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
                        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                        color = Color.Transparent,
                    ) {
                    if (layout == LibraryLayout.LIST) {
                        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(96.dp)) { Cover(keys.firstNotNullOfOrNull { ItemActions.known[it] }, picked) }
                            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                Text(n, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (keys.size == 1) "1 item" else "${keys.size} items",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else Column(Modifier.padding(bottom = 4.dp)) {
                        Cover(keys.firstNotNullOfOrNull { ItemActions.known[it] }, picked)
                        Text(
                            n,
                            Modifier.padding(start = 2.dp, top = 8.dp),
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (keys.size == 1) "1 item" else "${keys.size} items",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    }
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
        LumenDialog(
            title = if (deleting.size == 1) "Delete ${deleting.first()}?" else "Delete ${deleting.size} playlists?",
            confirmLabel = "Delete",
            onConfirm = {
                Playlists.deleteAll(context, deleting)
                openName = null
                selected = emptySet()
                deleting = emptySet()
            },
            onDismiss = { deleting = emptySet() },
        ) {
            Text("Your files stay on the device.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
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
            .background(coverTint())
            .then(if (picked) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (item != null) {
            MediaThumbnail(item, Modifier.fillMaxSize(), shape = shape)
        } else {
            Icon(Ph.Playlist, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
        }
        if (picked) {
            Icon(
                Ph.CheckCircleFill,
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
        Action(Ph.X, "Cancel") { onDone() }
        Text("Add to $name", Modifier.weight(1f).padding(horizontal = 8.dp),
            style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        PillAction(
            if (selected.isEmpty()) "Add" else "Add ${selected.size}",
            { Playlists.add(context, name, selected.toList()); onDone() },
            primary = true,
            enabled = selected.isNotEmpty(),
        )
    }
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text("Search videos and songs") },
        leadingIcon = { Icon(Ph.MagnifyingGlass, null) },
        singleLine = true,
        shape = MaterialTheme.shapes.extraLarge,
    )
    Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("All", "Videos", "Songs").forEachIndexed { i, label ->
            LumenChip(label, filter == i, { filter = i })
        }
    }
    LazyColumn(
        Modifier.weight(1f),
        contentPadding = PaddingValues(bottom = 96.dp + LocalBottomBarInset.current),
    ) {
        items(shown, key = { it.key() }) { item ->
            val k = item.key()
            val toggle = { selected = if (k in selected) selected - k else selected + k }
            Entry(item, friendlyTitle(item.title), detail(item), toggle) {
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
private fun Entry(item: MediaItem?, title: String, subtitle: String, onClick: () -> Unit, actions: @Composable RowScope.() -> Unit) {
    Surface(
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth().rowDivider(if (item != null) 118.dp else 0.dp),
    ) {
        Row(
            Modifier.clickable(onClick = onClick).padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (item != null) {
                MediaThumbnail(
                    item,
                    Modifier.width(104.dp).height(64.dp),
                    shape = RoundedCornerShape(20.dp),
                    targetSizePx = 280,
                )
                Spacer(Modifier.width(14.dp))
            }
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
        PillAction(action, onClick, Modifier.padding(top = 12.dp))
    }
}

/** onSave returns false when the name is already taken. */
@Composable
private fun NameDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Boolean) {
    var value by remember { mutableStateOf(initial) }
    var taken by remember { mutableStateOf(false) }
    LumenDialog(
        title = title,
        confirmLabel = "Save",
        onConfirm = { if (onSave(value.trim())) onDismiss() else taken = true },
        onDismiss = onDismiss,
        confirmEnabled = value.isNotBlank(),
    ) {
        TextField(
            value = value,
            onValueChange = { value = it; taken = false },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Playlist name") },
            singleLine = true,
            isError = taken,
            supportingText = if (taken) ({ Text("That name is already used.") }) else null,
            shape = RoundedCornerShape(24.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                errorContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent,
            ),
        )
    }
}
