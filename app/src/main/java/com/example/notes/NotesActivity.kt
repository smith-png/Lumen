package com.example.notes

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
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
        Surface(Modifier.fillMaxSize(), color = frameColor()) {
          Box(Modifier.systemBarsPadding().imePadding()) { Notes(::finish, intent.getStringExtra("open")) }
        }
      }
    }
  }
}

@Composable
private fun Notes(onExit: () -> Unit, start: String?) {
  val context = LocalContext.current
  val wide = LocalConfiguration.current.screenWidthDp >= 600
  var open by rememberSaveable { mutableStateOf(start) }
  var showList by rememberSaveable { mutableStateOf(start == null) }
  var folder by rememberSaveable { mutableStateOf("") }
  var query by rememberSaveable { mutableStateOf("") }
  var version by remember { mutableIntStateOf(0) }
  val tablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
  var media by rememberSaveable { mutableStateOf(false) }
  var play by remember { mutableStateOf<MediaRef?>(null) }
  var stamp by remember { mutableStateOf<String?>(null) }
  var playing by remember { mutableStateOf<MediaRef?>(null) }
  val insert: (String) -> Unit = { stamp = it }
  val playFrom: (MediaRef) -> Unit = {
    play = it
    media = true
  }
  val toggle: () -> Unit = { media = !media }
  var tabList by rememberSaveable { mutableStateOf(start.orEmpty()) }
  var asList by remember { mutableStateOf(NoteStore.prefs(context).getBoolean("list", false)) }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { version++ }
  LaunchedEffect(Unit) {
    if (start != null) {
      NoteStore.opened(context, File(start))
      version++
    }
  }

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
    NoteStore.opened(context, File(path))
    version++
  }
  val recents = remember(version) { NoteStore.recents(context) }
  val shown = notes.filter { (file, text) ->
    val parent = if (file.parentFile == root) "" else file.parentFile?.name.orEmpty()
    val here = when (folder) {
      "" -> !parent.startsWith(".")
      RECENT -> file.relativeTo(root).path in recents && parent != TRASH
      else -> parent == folder
    }
    here && (file.nameWithoutExtension.contains(query, true) || text.contains(query, true))
  }.sortedWith(
    if (folder == RECENT) compareBy { recents.indexOf(it.first.relativeTo(root).path) }
    else compareByDescending { it.first.relativeTo(root).path in pins },
  )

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
        val chips = listOf("" to "All", RECENT to "Recent") + folders.map { it to it } + listOf(ARCHIVE to "Archive", TRASH to "Trash")
        AssistChip({
          asList = !asList
          NoteStore.prefs(context).edit().putBoolean("list", asList).apply()
        }, { Text(if (asList) "Grid view" else "List view") })
        chips.forEach { (key, label) -> FilterChip(folder == key, { folder = key }, { Text(label) }) }
        notes.filter { it.first.parentFile?.name != TRASH }.flatMap { note -> TAG.findAll(note.second).map { it.value }.toList() }
          .distinct().sorted().forEach { tag ->
            FilterChip(query == tag, { query = if (query == tag) "" else tag }, { Text(tag) })
          }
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
        notes = notes.filter { it.first.parentFile?.name != TRASH },
        version = version,
        onOpen = ::show,
        stamp = stamp,
        playing = playing,
        onStamped = { stamp = null },
        onPlay = playFrom.takeIf { tablet },
        onMedia = toggle.takeIf { tablet },
      )
    }
  }

  BackHandler(open != null) { open = null }
  val current = open
  SplitView(
    media, Modifier.fillMaxSize(),
    panel = {
      MediaPanel(
        play, { play = null },
        onStamp = insert.takeIf { current != null },
        onFrame = null,
        onClose = { media = false },
        onPlaying = { playing = it },
      )
    },
  ) {
    if (wide) NotesFrame(
      Modifier,
      rail = {
        RailIcon(Ph.ArrowLeft, "Back to library", false, onExit)
        RailIcon(Ph.Rows, "Note list", showList) { showList = !showList }
      },
    ) {
      Row(Modifier.fillMaxSize()) {
        if (showList) {
          list(Modifier.width(320.dp).fillMaxHeight())
          VerticalDivider()
        }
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
  notes: List<Pair<File, String>>,
  version: Int,
  onOpen: (String) -> Unit,
  stamp: String?,
  playing: MediaRef?,
  onStamped: () -> Unit,
  onPlay: ((MediaRef) -> Unit)?,
  onMedia: (() -> Unit)?,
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
  var links by remember { mutableStateOf(false) }
  var card by remember { mutableStateOf<String?>(null) }
  var typing by remember { mutableStateOf(false) }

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
        if (NoteStore.renameLinks(context, old.nameWithoutExtension, target.nameWithoutExtension)) {
          val text = NoteStore.relinkText(body.text, old.nameWithoutExtension, target.nameWithoutExtension)
          body = body.copy(text = text)
          saved = text
          NoteStore.write(target, text)
        }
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

  fun follow(name: String) {
    save()
    val found = NoteStore.find(context, name)
    val clean = NoteStore.clean(name)
    if (found != null) onOpen(found.path)
    else if (clean.isNotEmpty()) {
      val new = File(root, "$clean.md")
      NoteStore.write(new, "")
      onChanged()
      onOpen(new.path)
    }
  }

  LaunchedEffect(stamp) {
    val link = stamp ?: return@LaunchedEffect
    val from = body.selection.min
    body = TextFieldValue(body.text.replaceRange(from, body.selection.max, link), TextRange(from + link.length))
    onStamped()
  }

  // Picks up link rewrites made by a rename elsewhere, if nothing is unsaved here.
  LaunchedEffect(version) {
    if (!gone && body.text == saved && file.exists()) {
      val disk = file.readText()
      if (disk != saved) {
        body = body.copy(text = disk)
        saved = disk
      }
    }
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
      if (onMedia != null) TextButton(onMedia) { Text("Media") }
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
      } else TextButton({
        save()
        LibraryFiles.trash(context, file)
        gone = true
        onChanged()
        onClose()
      }) { Text("Delete") }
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
      Modifier.weight(1f).fillMaxWidth().onFocusChanged { typing = it.isFocused },
      textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onBackground),
      cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
      visualTransformation = livePreview(
        if (typing) body.selection.min else -1,
        if (typing) body.selection.max else -1,
        MaterialTheme.colorScheme.primary,
      ),
    )
    Row(Modifier.horizontalScroll(rememberScrollState())) {
      TextButton({ links = true }) { Text("Backlinks") }
      if (onPlay != null) TextButton({
        save()
        card = body.text.substring(body.selection.min, body.selection.max)
      }) { Text("Flashcard") }
      TextButton({
        val from = body.selection.min
        val to = body.selection.max
        val inner = body.text.substring(from, to)
        body = TextFieldValue(body.text.replaceRange(from, to, "[[$inner]]"), TextRange(from + 2 + inner.length))
      }) { Text("Link") }
      TextButton({ body = body.wrap("**") }) { Text("Bold") }
      TextButton({ body = body.wrap("*") }) { Text("Italic") }
      listOf("Heading" to "## ", "List" to "- ", "Checkbox" to "- [ ] ", "Quote" to "> ", "Callout" to "> [!note] ").forEach { (label, mark) ->
        TextButton({ body = body.prefixLine(mark) }) { Text(label) }
      }
    }
    val cursor = body.selection.start
    // Suggestions while a [[link is being typed.
    val typed = OPEN_LINK.find(body.text.substring(0, cursor))?.groupValues?.get(1)
    if (typed != null) Row(Modifier.horizontalScroll(rememberScrollState())) {
      notes.map { it.first.nameWithoutExtension }.filter { it.contains(typed, true) }.distinct().take(8).forEach { name ->
        SuggestionChip({
          val from = cursor - typed.length
          val rest = body.text.substring(cursor).removePrefix("]]")
          body = TextFieldValue(body.text.substring(0, from) + name + "]]" + rest, TextRange(from + name.length + 2))
        }, { Text(name) }, Modifier.padding(end = 6.dp))
      }
    }
    val here = LINK.findAll(body.text).firstOrNull { cursor > it.range.first && cursor <= it.range.last }
    if (here != null) {
      val name = here.groupValues[1].trim()
      val sticky = STICKY_ID.find(here.value)?.groupValues?.get(1)
      val moment = mediaRef(here.value)
      if (moment != null) {
        if (onPlay != null) TextButton({ onPlay(moment) }) { Text("Play from ${clock(moment.ms)}") }
      } else if (sticky == null) TextButton({ follow(name) }) { Text("Open $name") }
      else TextButton({
        save()
        val target = NoteStore.sticky(context, sticky)
        if (target == null) Toast.makeText(context, "That sticky note is gone.", Toast.LENGTH_SHORT).show()
        else context.startActivity(
          Intent(context, HandActivity::class.java).putExtra("file", target.path).putExtra("sticky", sticky),
        )
      }) { Text("Open sticky note in $name") }
    }
    // A typed time can be linked to whatever is playing beside the note.
    val time = TYPED_TIME.findAll(body.text).firstOrNull { cursor >= it.range.first && cursor <= it.range.last + 1 }
    if (playing != null && here == null && time != null) {
      TextButton({
        val link = timeLink(time.value, playing)
        body = TextFieldValue(
          body.text.replaceRange(time.range.first, time.range.last + 1, link), TextRange(time.range.first + link.length),
        )
      }) { Text("Link ${time.value} to ${if (playing.video) "video" else "song"}") }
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

  card?.let { CardDialog(it, file, 0) { card = null } }

  if (links) {
    val name = file.nameWithoutExtension
    val others = notes.filter { it.first.path != file.path }
    val linked = others.filter { NoteStore.linksTo(it.second, name) }
    val mentioned = others.filter { it !in linked && it.second.contains(name, true) }
    AlertDialog(
      onDismissRequest = { links = false },
      title = { Text("Backlinks") },
      text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
          listOf("Linked" to linked, "Unlinked mentions" to mentioned).forEach { (heading, list) ->
            Text("$heading (${list.size})", style = MaterialTheme.typography.titleSmall)
            list.forEach { (other, _) ->
              TextButton({
                links = false
                save()
                onOpen(other.path)
              }) { Text(other.nameWithoutExtension) }
            }
          }
        }
      },
      confirmButton = { TextButton({ links = false }) { Text("Close") } },
    )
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

private val LINK = Regex("\\[\\[([^\\[\\]|#\n]+)[^\\[\\]\n]*\\]\\]")
private val OPEN_LINK = Regex("\\[\\[([^\\[\\]|#\n]*)$")
private val STICKY_ID = Regex("#\\^([0-9a-f]{8})")
private val TAG = Regex("(?<![\\w#/])#\\p{L}[\\w/-]*")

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

/** Hides Markdown marks except on the cursor's line, and styles what they wrapped. */
private fun livePreview(from: Int, to: Int, link: Color) = VisualTransformation { source ->
  val preview = Preview(source.text, from, to)
  val styled = AnnotatedString.Builder(preview.shown)
  preview.spans.forEach {
    val style = when (it.kind) {
      CALLOUT_SPAN -> SpanStyle(background = link.copy(alpha = 0.16f))
      BOLD_SPAN -> SpanStyle(fontWeight = FontWeight.Bold)
      ITALIC_SPAN -> SpanStyle(fontStyle = FontStyle.Italic)
      LINK_SPAN -> SpanStyle(color = link, textDecoration = TextDecoration.Underline)
      else -> SpanStyle(fontSize = listOf(26.sp, 22.sp, 19.sp)[it.kind - 1], fontWeight = FontWeight.Bold)
    }
    styled.addStyle(style, preview.toShown[it.start], preview.toShown[it.end])
  }
  TransformedText(
    styled.toAnnotatedString(),
    object : OffsetMapping {
      override fun originalToTransformed(offset: Int) = preview.toShown[offset]
      override fun transformedToOriginal(offset: Int) = preview.toSource[offset]
    },
  )
}
