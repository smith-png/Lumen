package com.example.notes

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.ui.icons.Ph
import com.example.ui.theme.LumenTheme
import java.io.File
import kotlinx.coroutines.delay

class NotesActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      LumenTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
          Box(Modifier.systemBarsPadding().imePadding()) { Notes(::finish) }
        }
      }
    }
  }
}

@Composable
private fun Notes(onExit: () -> Unit) {
  val context = LocalContext.current
  val wide = LocalConfiguration.current.screenWidthDp >= 600
  var open by rememberSaveable { mutableStateOf<String?>(null) }
  var folder by rememberSaveable { mutableStateOf("") }
  var query by rememberSaveable { mutableStateOf("") }
  var version by remember { mutableIntStateOf(0) }
  var tabList by rememberSaveable { mutableStateOf("") }
  var asList by remember { mutableStateOf(NoteStore.prefs(context).getBoolean("list", false)) }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { version++ }

  val root = remember(version) { NoteStore.root(context) }
  val notes = remember(version) { NoteStore.all(context).map { it to it.readText() } }
  val folders = remember(version) {
    root.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith(".") }.map { it.name }.sorted()
  }
  val pins = remember(version) { NoteStore.pins(context) }
  val tabs = tabList.split('\n').filter { it.isNotEmpty() && File(it).exists() }
  fun show(path: String) {
    if (path !in tabs) tabList = (tabs + path).takeLast(6).joinToString("\n")
    open = path
  }
  val shown = notes.filter { (file, text) ->
    val parent = if (file.parentFile == root) "" else file.parentFile?.name.orEmpty()
    val here = if (folder.isEmpty()) !parent.startsWith(".") else parent == folder
    here && (file.nameWithoutExtension.contains(query, true) || text.contains(query, true))
  }.sortedByDescending { it.first.relativeTo(root).path in pins }

  val list: @Composable (Modifier) -> Unit = { modifier ->
    Column(modifier) {
      Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onExit) { Icon(Ph.ArrowLeft, "Back") }
        OutlinedTextField(query, { query = it }, Modifier.weight(1f), placeholder = { Text("Search notes") }, singleLine = true)
        TextButton({
          val where = if (folder.isEmpty() || folder.startsWith(".")) root else File(root, folder)
          val file = NoteStore.free(File(where, "Untitled.md"))
          if (where != File(root, folder)) folder = ""
          NoteStore.write(file, "")
          show(file.path)
          version++
        }) { Text("New") }
      }
      Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val chips = listOf("" to "All") + folders.map { it to it } + listOf(ARCHIVE to "Archive", TRASH to "Trash")
        AssistChip({
          asList = !asList
          NoteStore.prefs(context).edit().putBoolean("list", asList).apply()
        }, { Text(if (asList) "Grid view" else "List view") })
        chips.forEach { (key, label) -> FilterChip(folder == key, { folder = key }, { Text(label) }) }
      }
      if (shown.isEmpty()) Text("No notes here", Modifier.padding(24.dp))
      LazyVerticalStaggeredGrid(
        if (asList) StaggeredGridCells.Fixed(1) else StaggeredGridCells.Adaptive(150.dp),
        Modifier.weight(1f),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalItemSpacing = 8.dp,
      ) {
        items(shown, key = { it.first.path }) { (file, text) ->
          OutlinedCard(onClick = { show(file.path) }) {
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
              val star = if (file.relativeTo(root).path in pins) "★ " else ""
              Text(star + file.nameWithoutExtension, style = MaterialTheme.typography.titleMedium)
              if (text.isNotBlank()) Text(text, maxLines = if (asList) 2 else 8, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            }
          }
        }
      }
    }
  }

  val editor: @Composable (String, Modifier) -> Unit = { path, modifier ->
    key(path) {
      Editor(
        File(path), root, folders, modifier,
        onClose = {
          tabList = tabList.split('\n').filter { it != open }.joinToString("\n")
          open = null
        },
        onRenamed = { new ->
          tabList = tabList.split('\n').joinToString("\n") { if (it == path) new else it }
          if (open == path) open = new
        },
        onChanged = { version++ },
      )
    }
  }

  BackHandler(open != null) { open = null }
  val current = open
  if (wide) {
    Row(Modifier.fillMaxSize()) {
      list(Modifier.width(320.dp).fillMaxHeight())
      VerticalDivider()
      Column(Modifier.weight(1f).fillMaxHeight()) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
          tabs.forEach { path ->
            FilterChip(path == current, { open = path }, { Text(File(path).nameWithoutExtension) }, Modifier.padding(end = 6.dp))
          }
        }
        if (current != null) editor(current, Modifier.weight(1f))
        else Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) { Text("Pick a note or make a new one") }
      }
    }
  } else if (current != null) editor(current, Modifier.fillMaxSize())
  else list(Modifier.fillMaxSize())
}

@Composable
private fun Editor(
  start: File,
  root: File,
  folders: List<String>,
  modifier: Modifier,
  onClose: () -> Unit,
  onRenamed: (String) -> Unit,
  onChanged: () -> Unit,
) {
  val context = LocalContext.current
  var pinned by remember { mutableStateOf(start.relativeTo(root).path in NoteStore.pins(context)) }
  var file by remember { mutableStateOf(start) }
  var title by remember { mutableStateOf(start.nameWithoutExtension) }
  var body by remember { mutableStateOf(TextFieldValue(if (start.exists()) start.readText() else "")) }
  var saved by remember { mutableStateOf(body.text) }
  var gone by remember { mutableStateOf(false) }
  var menu by remember { mutableStateOf(false) }
  var label by remember { mutableStateOf("") }
  var confirm by remember { mutableStateOf(false) }

  fun save() {
    if (gone) return
    var changed = false
    if (body.text != saved) {
      NoteStore.write(file, body.text)
      saved = body.text
      changed = true
    }
    val name = NoteStore.clean(title)
    if (name.isNotEmpty() && name != file.nameWithoutExtension) {
      val target = NoteStore.free(File(file.parentFile, "$name.md"))
      val old = file
      if (old.renameTo(target)) {
        NoteStore.relink(context, old, target)
        file = target
        onRenamed(target.path)
        changed = true
      }
    }
    if (changed) onChanged()
  }

  fun moveTo(folder: File) {
    save()
    NoteStore.relink(context, file, NoteStore.move(file, folder))
    gone = true
    onChanged()
    onClose()
  }

  LaunchedEffect(body.text) {
    delay(600)
    if (!gone && body.text != saved) {
      NoteStore.write(file, body.text)
      saved = body.text
    }
  }
  LifecycleEventEffect(Lifecycle.Event.ON_STOP) { save() }
  DisposableEffect(Unit) { onDispose { save() } }

  val inTrash = file.parentFile?.name == TRASH
  Column(modifier.padding(horizontal = 16.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClose) { Icon(Ph.ArrowLeft, "Close note") }
      Spacer(Modifier.weight(1f))
      TextButton({
        save()
        NoteStore.togglePin(context, file)
        pinned = !pinned
        onChanged()
      }) { Text(if (pinned) "Unpin" else "Pin") }
      TextButton({ menu = true }) { Text("Move") }
      if (inTrash) {
        TextButton({
          if (confirm) {
            gone = true
            file.delete()
            onChanged()
            onClose()
          } else confirm = true
        }) { Text(if (confirm) "Tap to confirm" else "Delete forever") }
      } else TextButton({ moveTo(File(root, TRASH)) }) { Text("Delete") }
    }
    BasicTextField(
      title,
      { title = it },
      Modifier.fillMaxWidth().padding(vertical = 8.dp),
      textStyle = MaterialTheme.typography.headlineSmall.copy(color = MaterialTheme.colorScheme.onBackground),
      cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
      singleLine = true,
    )
    BasicTextField(
      body,
      { body = it },
      Modifier.weight(1f).fillMaxWidth(),
      textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onBackground),
      cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
      visualTransformation = MarkdownStyle,
    )
    Row(Modifier.horizontalScroll(rememberScrollState())) {
      TextButton({ body = body.wrap("**") }) { Text("Bold") }
      TextButton({ body = body.wrap("*") }) { Text("Italic") }
      listOf("Heading" to "## ", "List" to "- ", "Checkbox" to "- [ ] ", "Quote" to "> ").forEach { (label, mark) ->
        TextButton({ body = body.prefixLine(mark) }) { Text(label) }
      }
    }
    // Ticks or unticks the checkbox on the cursor's line.
    val at = body.selection.start
    val line = if (at == 0) 0 else body.text.lastIndexOf('\n', at - 1) + 1
    val mark = body.text.substring(line).take(6)
    if (mark == "- [ ] " || mark == "- [x] ") {
      TextButton({
        val next = if (mark == "- [ ] ") "x" else " "
        body = body.copy(text = body.text.replaceRange(line + 3, line + 4, next))
      }) { Text(if (mark == "- [ ] ") "Tick this item" else "Untick this item") }
    }
  }

  if (menu) AlertDialog(
    onDismissRequest = { menu = false },
    title = { Text("Move to") },
    text = {
      Column {
        TextButton({ moveTo(root) }) { Text("All notes") }
        TextButton({ moveTo(File(root, ARCHIVE)) }) { Text("Archive") }
        folders.forEach { name -> TextButton({ moveTo(File(root, name)) }) { Text(name) } }
        OutlinedTextField(label, { label = it }, label = { Text("New label") }, singleLine = true)
      }
    },
    confirmButton = {
      TextButton({ moveTo(File(root, NoteStore.clean(label))) }, enabled = NoteStore.clean(label).isNotEmpty()) { Text("Create and move") }
    },
  )
}

/** Puts [mark] on both sides of the selection, leaving the cursor inside. */
private fun TextFieldValue.wrap(mark: String): TextFieldValue {
  val from = selection.min
  val to = selection.max
  val changed = text.substring(0, from) + mark + text.substring(from, to) + mark + text.substring(to)
  return TextFieldValue(changed, TextRange(from + mark.length, to + mark.length))
}

private fun TextFieldValue.prefixLine(mark: String): TextFieldValue {
  val at = selection.min
  val line = if (at == 0) 0 else text.lastIndexOf('\n', at - 1) + 1
  return TextFieldValue(text.substring(0, line) + mark + text.substring(line), TextRange(at + mark.length))
}

/** Sizes headings and bolds **text** while typing; the Markdown marks stay visible. */
private val MarkdownStyle = VisualTransformation { source ->
  val styled = AnnotatedString.Builder(source.text)
  Regex("(?m)^(#{1,3}) .*$").findAll(source.text).forEach {
    val size = listOf(26.sp, 22.sp, 19.sp)[it.groupValues[1].length - 1]
    styled.addStyle(SpanStyle(fontSize = size, fontWeight = FontWeight.Bold), it.range.first, it.range.last + 1)
  }
  Regex("\\*\\*[^*\\n]+\\*\\*").findAll(source.text).forEach {
    styled.addStyle(SpanStyle(fontWeight = FontWeight.Bold), it.range.first, it.range.last + 1)
  }
  TransformedText(styled.toAnnotatedString(), OffsetMapping.Identity)
}
