package com.example.notes

import android.os.Bundle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.KeyboardOptions
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.widget.Toast
import android.os.Build
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.RectF
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.icons.Ph
import com.example.ui.theme.LumenTheme
import java.io.File

private val PENS = listOf("Blue" to 0xFF1A237E, "Black" to 0xFF111111, "Red" to 0xFFC62828, "Green" to 0xFF2E7D32)
private val MARKERS = listOf("Yellow" to 0x66FFD54FL, "Green" to 0x6681C784L, "Pink" to 0x66F06292L, "Blue" to 0x6664B5F6L)
private val PAPERS = listOf("Blank", "Ruled", "Grid", "Dots")

/** Full-screen handwriting and PDF marking. The "file" extra is the .ink file or the PDF. */
class HandActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val path = intent.getStringExtra("file") ?: return finish()
    setContent {
      LumenTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
          val given = File(path)
          val pdf = given.takeIf { it.extension.equals("pdf", true) }
          HandScreen(
            if (pdf == null) given else File(given.parentFile, "${given.nameWithoutExtension}.$INK"),
            pdf, intent.getStringExtra("sticky"), ::finish,
          )
        }
      }
    }
  }
}

@Composable
private fun HandScreen(file: File, pdf: File?, reveal: String?, onBack: () -> Unit) {
  val context = LocalContext.current
  var jumping by remember { mutableStateOf<String?>(null) }
  val prefs = remember { NoteStore.prefs(context) }
  var layout by remember { mutableIntStateOf(prefs.getInt("pdfView", SCROLL)) }
  var dark by remember { mutableStateOf(prefs.getBoolean("pdfDark", false)) }
  var views by remember { mutableStateOf(false) }
  var thumbnails by remember { mutableStateOf(false) }
  var searching by remember { mutableStateOf(false) }
  var found by remember { mutableStateOf<Map<Int, List<RectF>>>(emptyMap()) }
  var tool by remember { mutableIntStateOf(PEN) }
  var pen by remember { mutableIntStateOf(0) }
  var marker by remember { mutableIntStateOf(0) }
  var thick by remember { mutableIntStateOf(1) }
  var paper by remember { mutableIntStateOf(-1) }
  var page by remember { mutableStateOf(1 to 1) }
  var view by remember { mutableStateOf<HandView?>(null) }
  var name by remember { mutableStateOf(file.nameWithoutExtension) }
  var renaming by remember { mutableStateOf<String?>(null) }
  var deleting by remember { mutableStateOf(false) }
  var endless by remember { mutableStateOf<Boolean?>(null) }
  var sticky by remember { mutableStateOf<Sticky?>(null) }
  var selected by remember { mutableStateOf(false) }

  val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
    val out = uri?.let { runCatching { context.contentResolver.openOutputStream(it) }.getOrNull() }
    if (out != null) view?.export(out) { ok -> toast(context, if (ok) "Copy saved" else "Could not save the copy") }
  }

  Column(Modifier.fillMaxSize().systemBarsPadding()) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      IconButton(onBack) { Icon(Ph.ArrowLeft, "Back") }
      TextButton({ renaming = name }, enabled = pdf == null) { Text(name) }
      listOf("Pen", "Highlighter", "Eraser").forEachIndexed { i, name ->
        FilterChip(tool == i, { tool = i }, { Text(name) })
      }
      FilterChip(tool == STICKY, { tool = STICKY }, { Text("Sticky note") })
      FilterChip(tool == LASSO, { tool = LASSO }, { Text("Lasso") })
      if (selected) {
        TextButton({ view?.deleteSelected() }) { Text("Delete selection") }
        TextButton({ view?.resizeSelected(1.2f) }) { Text("Bigger") }
        TextButton({ view?.resizeSelected(1f / 1.2f) }) { Text("Smaller") }
        TextButton({ pen = (pen + 1) % PENS.size; view?.recolorSelected(PENS[pen].second.toInt()) }) { Text("Recolour") }
      }
      if (pdf != null && Build.VERSION.SDK_INT >= 35) FilterChip(tool == TEXT, { tool = TEXT }, { Text("Text highlight") })
      if (tool == PEN || tool == MARKER) {
        val colors = if (tool == PEN) PENS else MARKERS
        val chosen = if (tool == PEN) pen else marker
        TextButton({ if (tool == PEN) pen = (pen + 1) % PENS.size else marker = (marker + 1) % MARKERS.size }) {
          Text(colors[chosen].first)
        }
        TextButton({ thick = (thick + 1) % 3 }) { Text(listOf("Fine", "Medium", "Thick")[thick]) }
      }
      TextButton({ view?.undo() }) { Text("Undo") }
      if (pdf == null) FilterChip(endless == true, { endless = !(endless ?: false) }, { Text("Infinite") })
      if (pdf == null) TextButton({ view?.let { paper = (it.paper + 1) % PAPERS.size } }) {
        Text(if (paper < 0) "Paper" else PAPERS[paper])
      } else TextButton({ save.launch("$name (marked).pdf") }) { Text("Export") }
      if (pdf != null) TextButton({ thumbnails = true }) { Text("Pages") }
      if (pdf != null && Build.VERSION.SDK_INT >= 35) TextButton({ searching = true }) { Text("Search") }
      if (found.isNotEmpty()) TextButton({ found = emptyMap() }) { Text("Clear search") }
      if (pdf != null) Box {
        TextButton({ views = true }) { Text("View") }
        DropdownMenu(views, { views = false }) {
          listOf("Single page", "Continuous scroll", "Two pages", "Booklet", "Side scroll").forEachIndexed { i, label ->
            DropdownMenuItem({ Text((if (layout == i) "✓ " else "") + label) }, {
              layout = i
              prefs.edit().putInt("pdfView", i).apply()
              views = false
            })
          }
          DropdownMenuItem({ Text((if (dark) "✓ " else "") + "Dark pages") }, {
            dark = !dark
            prefs.edit().putBoolean("pdfDark", dark).apply()
            views = false
          })
        }
      }
      TextButton({ view?.turn(-1) }) { Text("Prev") }
      TextButton({ jumping = "" }) { Text("${page.first}/${page.second}") }
      TextButton({ view?.turn(1) }) { Text("Next") }
      TextButton({ deleting = true }) { Text("Delete") }
    }
    AndroidView(
      factory = { ctx ->
        HandView(ctx, file, pdf, { toast(ctx, it) }) { at, of -> page = at to of }.also {
          view = it
          endless = it.endless
          it.onSticky = { note -> sticky = note }
          it.onSelected = { any -> selected = any }
          reveal?.let(it::reveal)
        }
      },
      update = {
        it.tool = tool
        it.color = (if (tool == MARKER) MARKERS[marker] else PENS[pen]).second.toInt()
        it.width2 = if (tool == MARKER) listOf(8f, 14f, 22f)[thick] else listOf(1.2f, 2f, 3.5f)[thick]
        if (paper >= 0) it.paper = paper
        endless?.let { on -> it.endless = on }
        it.viewMode = layout
        it.dark = dark
        it.found = found
      },
      modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
    )
  }

  if (thumbnails && pdf != null) ThumbnailsDialog(pdf, page.first - 1, {
    view?.go(it)
    thumbnails = false
  }) { thumbnails = false }
  if (searching && pdf != null && Build.VERSION.SDK_INT >= 35) SearchDialog(pdf, { found = it }, {
    view?.go(it)
    searching = false
  }) { searching = false }
  sticky?.let { note ->
    var text by remember(note.id) { mutableStateOf(note.text) }
    var open by remember(note.id) { mutableStateOf(note.open) }
    fun done() {
      // An empty note is dropped.
      if (text.isBlank()) view?.remove(note)
      else if (text != note.text || open != note.open) view?.keep(note.copy(text = text, open = open))
      sticky = null
    }
    AlertDialog(
      onDismissRequest = ::done,
      title = { Text("Sticky note") },
      text = {
        Column {
          OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 260.dp))
          FilterChip(open, { open = !open }, { Text("Show text on page") })
          TextButton({
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Sticky link", "[[$name#^${note.id}]]"))
            toast(context, "Link copied. Paste it into a note.")
          }, enabled = text.isNotBlank()) { Text("Copy link") }
        }
      },
      confirmButton = { TextButton(::done) { Text("Done") } },
      dismissButton = {
        TextButton({
          view?.remove(note)
          sticky = null
        }) { Text("Delete") }
      },
    )
  }
  jumping?.let { typed ->
    AlertDialog(
      onDismissRequest = { jumping = null },
      title = { Text("Go to page") },
      text = {
        OutlinedTextField(typed, { jumping = it.filter(Char::isDigit).take(5) }, singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
      },
      confirmButton = {
        TextButton({
          typed.toIntOrNull()?.let { view?.go(it - 1) }
          jumping = null
        }) { Text("Go") }
      },
      dismissButton = { TextButton({ jumping = null }) { Text("Cancel") } },
    )
  }
  renaming?.let { typed ->
    AlertDialog(
      onDismissRequest = { renaming = null },
      title = { Text("Rename note") },
      text = { OutlinedTextField(typed, { renaming = it }, singleLine = true) },
      confirmButton = {
        TextButton({
          view?.rename(typed)?.let { name = it }
          renaming = null
        }) { Text("Rename") }
      },
      dismissButton = { TextButton({ renaming = null }) { Text("Cancel") } },
    )
  }
  if (deleting) AlertDialog(
    onDismissRequest = { deleting = false },
    title = { Text("Delete this note?") },
    text = { Text(if (pdf == null) "It is removed for good, with all its pages." else "Lumen's copy of the PDF and its marks are removed. Your original file stays.") },
    confirmButton = {
      TextButton({
        view?.delete()
        pdf?.delete()
        onBack()
      }) { Text("Delete") }
    },
    dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } },
  )
}

private fun toast(context: Context, message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
