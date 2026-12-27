@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.example.notes

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.example.ui.components.LumenChip
import com.example.ui.components.LumenDialog
import com.example.ui.components.PillAction
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.ui.icons.Ph
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Moving, trashing and restoring. A PDF and its marks always travel together. */
object LibraryFiles {
  private fun parts(file: File) =
    if (file.extension == "md") listOf(file)
    else listOf("pdf", INK).map { File(file.parentFile, "${file.nameWithoutExtension}.$it") }.filter { it.exists() }

  fun move(context: Context, file: File, folder: File): List<File> {
    if (file.parentFile == folder) return emptyList()
    folder.mkdirs()
    val exts = if (file.extension == "md") listOf("md") else listOf("pdf", INK)
    var name = file.nameWithoutExtension
    var n = 2
    while (exts.any { File(folder, "$name.$it").exists() }) name = "${file.nameWithoutExtension} ${n++}"
    return parts(file).mapNotNull { old ->
      val target = File(folder, "$name.${old.extension}")
      if (!old.renameTo(target)) null else target.also {
        NoteStore.relink(context, old, it)
        Cards.relink(context, old, it)
      }
    }
  }

  fun trash(context: Context, file: File) {
    val root = NoteStore.root(context)
    val from = file.parentFile?.relativeTo(root)?.path.orEmpty()
    move(context, file, File(root, TRASH)).forEach {
      NoteStore.prefs(context).edit().putString("origin:${it.name}", from).apply()
    }
  }

  fun restore(context: Context, file: File) {
    val from = NoteStore.prefs(context).getString("origin:${file.name}", "").orEmpty()
    move(context, file, File(NoteStore.root(context), from))
  }

  fun erase(context: Context, file: File) {
    parts(file).forEach {
      if (it.relativeTo(NoteStore.root(context)).path in NoteStore.pins(context)) NoteStore.togglePin(context, it)
      NoteStore.prefs(context).edit().remove("origin:${it.name}").apply()
      it.delete()
    }
  }

  /** Every note, PDF and handwritten note directly or deeply inside [folder]. */
  fun documents(folder: File): List<File> = folder.walkTopDown()
    .onEnter { it == folder || !it.name.startsWith(".") }
    .filter {
      it.isFile && (it.extension == "md" || it.extension == "pdf" ||
        it.extension == INK && !File(it.parentFile, "${it.nameWithoutExtension}.pdf").exists())
    }.toList()

  /** The files go to Trash one by one, then the empty folders are removed. */
  fun trashFolder(context: Context, folder: File) {
    documents(folder).forEach { trash(context, it) }
    folder.walkBottomUp().filter { it.isDirectory }.forEach { it.delete() }
  }
}

private val covers = LruCache<String, Bitmap>(60)
private val rendering = Mutex()

@Composable
private fun Cover(file: File) {
  val key = file.path + file.lastModified()
  val picture by produceState<Bitmap?>(covers.get(key), key) {
    if (value == null) value = withContext(Dispatchers.IO) {
      rendering.withLock {
        runCatching {
          PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
            pdf.openPage(0).use { page ->
              val bitmap = Bitmap.createBitmap(300, (300 * page.height / page.width).coerceIn(1, 600), Bitmap.Config.ARGB_8888)
              bitmap.eraseColor(android.graphics.Color.WHITE)
              page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
              bitmap.also { covers.put(key, it) }
            }
          }
        }.getOrNull()
      }
    }
  }
  val shown = picture
  if (shown != null) Image(shown.asImageBitmap(), null, Modifier.fillMaxSize())
  else Icon(Ph.Notebook, null, Modifier.size(40.dp))
}

private val COLOURS = listOf(0xFF26A69A, 0xFF5C6BC0, 0xFFEF5350, 0xFFFFA726, 0xFF66BB6A, 0xFFAB47BC)
private const val DOCUMENTS = "Documents"
private const val FAVOURITES = "Favourites"
private const val RECENTS = "Recents"
private const val BIN = "Trash"

@Composable
fun Library(bottomBar: @Composable () -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val prefs = remember { NoteStore.prefs(context) }
  val tablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
  var section by rememberSaveable { mutableStateOf(DOCUMENTS) }
  var path by rememberSaveable { mutableStateOf("") }
  var tab by rememberSaveable { mutableIntStateOf(0) }
  var byName by remember { mutableStateOf(prefs.getBoolean("byName", false)) }
  var asList by remember { mutableStateOf(prefs.getBoolean("list", false)) }
  var version by remember { mutableIntStateOf(0) }
  var picked by remember { mutableStateOf(emptySet<File>()) }
  var adding by remember { mutableStateOf(false) }
  var naming by remember { mutableStateOf<String?>(null) }
  var moving by remember { mutableStateOf(false) }
  var erasing by remember { mutableStateOf(false) }
  var folderMenu by remember { mutableStateOf<File?>(null) }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { version++ }

  val root = remember(version) { NoteStore.root(context) }
  val here = File(root, path).takeIf { it.isDirectory } ?: root
  fun rel(file: File) = file.relativeTo(root).path
  fun done() {
    picked = emptySet()
    version++
  }
  fun open(file: File) {
    NoteStore.opened(context, file)
    context.startActivity(
      if (file.extension == "md") Intent(context, NotesActivity::class.java).putExtra("open", file.path)
      else Intent(context, HandActivity::class.java).putExtra("file", file.path),
    )
  }

  val folders = remember(version, section, path) {
    if (section != DOCUMENTS) emptyList()
    else here.listFiles().orEmpty().filter { it.isDirectory && !it.name.startsWith(".") }.sortedBy { it.name.lowercase() }
  }
  val files = remember(version, section, path, tab, byName) {
    val pins = NoteStore.pins(context)
    val recents = NoteStore.recents(context)
    val found = when (section) {
      DOCUMENTS -> LibraryFiles.documents(here).filter { it.parentFile == here }
      BIN -> LibraryFiles.documents(File(root, TRASH))
      FAVOURITES -> LibraryFiles.documents(root).filter { rel(it) in pins }
      else -> LibraryFiles.documents(root).filter { rel(it) in recents }
    }.filter { tab == 0 || (tab == 1) == (it.extension == "pdf") }
    when {
      section == RECENTS -> found.sortedBy { recents.indexOf(rel(it)) }
      byName -> found.sortedBy { it.name.lowercase() }
      else -> found.sortedByDescending { it.lastModified() }
    }
  }

  val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) scope.launch {
      val folder = if (section == DOCUMENTS) here else root
      val copy = withContext(Dispatchers.IO) {
        runCatching {
          val shown = context.contentResolver.query(
            uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null,
          )?.use { if (it.moveToFirst()) it.getString(0) else null }
          val name = NoteStore.clean(shown.orEmpty().substringBeforeLast('.')).ifEmpty { "PDF" }
          val target = NoteStore.free(File(folder, "$name.pdf"))
          context.contentResolver.openInputStream(uri)!!.use { input -> target.outputStream().use { input.copyTo(it) } }
          target
        }.getOrNull()
      }
      version++
      if (copy != null) open(copy)
    }
  }

  BackHandler(picked.isNotEmpty() || (section == DOCUMENTS && path.isNotEmpty())) {
    if (picked.isNotEmpty()) picked = emptySet() else path = path.substringBeforeLast('/', "")
  }

  NotesFrame(
    Modifier.background(if (tablet) frameColor() else MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding(),
    rail = {
      com.example.ui.components.AppMenuButton()
      listOf(
        DOCUMENTS to Ph.Folder, FAVOURITES to Ph.Star, RECENTS to Ph.Clock, "Review" to Ph.Lightbulb, BIN to Ph.Trash,
      ).filter { tablet || it.first != "Review" }.forEach { (item, icon) ->
        RailIcon(icon, item, section == item) {
          if (item == "Review") context.startActivity(Intent(context, ReviewActivity::class.java))
          else {
            section = item
            path = ""
            picked = emptySet()
          }
        }
      }
    },
  ) {
    Column(Modifier.fillMaxSize().padding(start = 4.dp, top = 6.dp, end = 4.dp)) {
      if (picked.isEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(section, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
        if (section == DOCUMENTS) Box {
          IconButton({ adding = true }) { Icon(Ph.Plus, "New") }
          DropdownMenu(adding, { adding = false }) {
            fun item(file: String) {
              adding = false
              open(NoteStore.free(File(here, file)).also { if (it.extension == "md") NoteStore.write(it, "") })
            }
            DropdownMenuItem({ Text("Markdown note") }, { item("Untitled.md") })
            DropdownMenuItem({ Text("Handwritten note") }, { item("Handwritten.$INK") })
            DropdownMenuItem({ Text("Import PDF") }, {
              adding = false
              picker.launch(arrayOf("application/pdf"))
            })
            DropdownMenuItem({ Text("Folder") }, {
              adding = false
              naming = ""
            })
          }
        }
      }
      if (picked.isEmpty()) Column(Modifier.padding(horizontal = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf("All", "PDFs", "Notes").forEachIndexed { i, label -> LumenChip(label, tab == i, { tab = i }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          if (section != RECENTS) TextButton({
            byName = !byName
            prefs.edit().putBoolean("byName", byName).apply()
          }) { Text(if (byName) "Name" else "Date modified", color = MaterialTheme.colorScheme.onSurfaceVariant) }
          IconButton({
            asList = !asList
            prefs.edit().putBoolean("list", asList).apply()
          }) { Icon(if (asList) Ph.SquaresFour else Ph.Rows, "Change layout") }
        }
      } else Row(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp).height(56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        var more by remember { mutableStateOf(false) }
        IconButton({ picked = emptySet() }) { Icon(Ph.X, "Cancel selection") }
        Text("${picked.size} selected", Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleLarge)
        if (section == BIN) {
          IconButton({
            picked.forEach { LibraryFiles.restore(context, it) }
            done()
          }) { Icon(Ph.ArrowCounterClockwise, "Restore") }
          IconButton({ erasing = true }) { Icon(Ph.Trash, "Delete forever") }
        } else {
          IconButton({
            val pins = NoteStore.pins(context)
            val all = picked.all { rel(it) in pins }
            picked.filter { all || rel(it) !in pins }.forEach { NoteStore.togglePin(context, it) }
            done()
          }) { Icon(Ph.Star, "Favourite") }
          IconButton({
            picked.forEach { LibraryFiles.trash(context, it) }
            done()
          }) { Icon(Ph.Trash, "Trash") }
        }
        Box {
          IconButton({ more = true }) { Icon(Ph.DotsThreeVertical, "More") }
          DropdownMenu(more, { more = false }) {
            DropdownMenuItem({ Text("Select all") }, {
              more = false
              picked = files.toSet()
            })
            if (section != BIN) DropdownMenuItem({ Text("Move") }, {
              more = false
              moving = true
            })
          }
        }
      }
      if (section == DOCUMENTS && path.isNotEmpty()) TextButton({ path = path.substringBeforeLast('/', "") }) { Text("‹ $path") }
      if (files.isEmpty() && folders.isEmpty()) Text("Nothing here", Modifier.padding(24.dp))
      val grid = rememberLazyGridState()
      BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        val height = maxHeight
        LazyVerticalGrid(
          if (asList) GridCells.Fixed(1) else GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), grid,
          contentPadding = PaddingValues(start = 12.dp, end = 28.dp, bottom = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(folders, key = { it.path }) { folder ->
            val colour = Color(COLOURS[prefs.getInt("colour:${rel(folder)}", 0) % COLOURS.size])
            OutlinedCard(Modifier.clip(MaterialTheme.shapes.medium).combinedClickable(onClick = { path = rel(folder) }, onLongClick = { folderMenu = folder })) {
              Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Ph.FolderFill, null, tint = colour)
                Spacer(Modifier.width(10.dp))
                Text(folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
          }
          items(files, key = { it.path }) { file ->
            val chosen = file in picked
            fun toggle() {
              picked = if (chosen) picked - file else picked + file
            }
            Box {
            Card(
              Modifier.clip(CardDefaults.shape).combinedClickable(
                onClick = { if (picked.isNotEmpty() || section == BIN) toggle() else open(file) },
                onLongClick = { toggle() },
              ),
              colors = CardDefaults.cardColors(
                if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
              ),
            ) {
              if (!asList) Box(Modifier.fillMaxWidth().height(150.dp).padding(8.dp), Alignment.Center) {
                when (file.extension) {
                  "pdf" -> Cover(file)
                  "md" -> Text(
                    remember(file.path, version) { file.bufferedReader().use { r -> r.readText().take(300) } },
                    style = MaterialTheme.typography.bodySmall,
                  )
                  else -> Icon(Ph.Notebook, null, Modifier.size(40.dp))
                }
              }
              val kind = when (file.extension) { "pdf" -> "PDF"; "md" -> "Note"; else -> "Handwritten" }
              Row(verticalAlignment = Alignment.CenterVertically) {
              if (asList) Box(Modifier.padding(8.dp).size(48.dp, 60.dp), Alignment.Center) {
                if (file.extension == "pdf") Cover(file) else Icon(Ph.Notebook, null)
              }
              Column(Modifier.weight(1f).padding(10.dp)) {
                Text(file.nameWithoutExtension, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(kind, style = MaterialTheme.typography.labelSmall)
              }
              }
            }
            if (chosen) Icon(
              Ph.CheckCircleFill, "Selected", Modifier.align(Alignment.TopEnd).padding(8.dp).size(24.dp),
              tint = MaterialTheme.colorScheme.primary,
            )
            }
          }
        }
        val total = grid.layoutInfo.totalItemsCount
        val seen = grid.layoutInfo.visibleItemsInfo.size
        if (total > seen) Box(
          Modifier.align(Alignment.TopEnd).width(24.dp).fillMaxHeight().pointerInput(Unit) {
            detectVerticalDragGestures { change, _ ->
              val at = (change.position.y / size.height).coerceIn(0f, 1f)
              scope.launch { grid.scrollToItem((at * (grid.layoutInfo.totalItemsCount - 1)).toInt().coerceAtLeast(0)) }
            }
          },
        ) {
          val at = (grid.firstVisibleItemIndex.toFloat() / (total - seen)).coerceIn(0f, 1f)
          Box(
            Modifier.align(Alignment.TopCenter).offset(y = (height - 48.dp) * at).size(6.dp, 48.dp)
              .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small),
          )
        }
      }
      bottomBar()
    }
  }

  naming?.let { typed ->
    val name = NoteStore.clean(typed)
    LumenDialog(
      title = "New folder",
      confirmLabel = "Create",
      confirmEnabled = name.isNotEmpty(),
      onConfirm = {
        File(here, name).mkdirs()
        naming = null
        version++
      },
      onDismiss = { naming = null },
    ) { OutlinedTextField(typed, { naming = it }, singleLine = true) }
  }
  if (moving) AlertDialog(
    onDismissRequest = { moving = false },
    title = { Text("Move to") },
    text = {
      val all = remember {
        root.walkTopDown().onEnter { it == root || !it.name.startsWith(".") }.filter { it.isDirectory }.toList()
      }
      Column(Modifier.verticalScroll(rememberScrollState())) {
        all.forEach { folder ->
          TextButton({
            picked.forEach { LibraryFiles.move(context, it, folder) }
            moving = false
            done()
          }) { Text(if (folder == root) DOCUMENTS else rel(folder)) }
        }
      }
    },
    confirmButton = { TextButton({ moving = false }) { Text("Cancel") } },
  )
  if (erasing) AlertDialog(
    onDismissRequest = { erasing = false },
    title = { Text("Delete ${picked.size} for good?") },
    confirmButton = {
      TextButton({
        picked.forEach { LibraryFiles.erase(context, it) }
        erasing = false
        done()
      }) { Text("Delete") }
    },
    dismissButton = { TextButton({ erasing = false }) { Text("Cancel") } },
  )
  folderMenu?.let { folder ->
    LumenDialog(
      title = folder.name,
      confirmLabel = "Next colour",
      onConfirm = {
        val key = "colour:${rel(folder)}"
        prefs.edit().putInt(key, (prefs.getInt(key, 0) + 1) % COLOURS.size).apply()
        folderMenu = null
        version++
      },
      onDismiss = { folderMenu = null },
    ) {
      Text("Deleting moves its files to Trash. Restoring them brings the folder back.")
      PillAction("Delete folder", {
        LibraryFiles.trashFolder(context, folder)
        folderMenu = null
        version++
      })
    }
  }
}
