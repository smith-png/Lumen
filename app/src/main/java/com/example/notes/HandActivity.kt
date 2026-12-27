package com.example.notes

import android.os.Bundle
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.saveable.rememberSaveable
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
            pdf, intent.getStringExtra("sticky"), intent.getIntExtra("page", -1), ::finish,
          )
        }
      }
    }
  }
}

@Composable
private fun HandScreen(file: File, pdf: File?, reveal: String?, start: Int, onBack: () -> Unit) {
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
  val tablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
  var media by rememberSaveable { mutableStateOf(false) }
  var play by remember { mutableStateOf<MediaRef?>(null) }
  var playing by remember { mutableStateOf<MediaRef?>(null) }

  val scope = rememberCoroutineScope()
  val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
    if (uri != null) scope.launch {
      val picture = withContext(Dispatchers.IO) { loadPicture(context, uri) }
      if (picture == null) toast(context, "Could not add that picture")
      else {
        tool = LASSO
        view?.addImage(picture.first, picture.second, picture.third)
      }
    }
  }
  val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
    val out = uri?.let { runCatching { context.contentResolver.openOutputStream(it) }.getOrNull() }
    if (out != null) view?.export(out) { ok -> toast(context, if (ok) "Copy saved" else "Could not save the copy") }
  }

  Column(Modifier.fillMaxSize().systemBarsPadding()) {
    var more by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton(onBack) { Icon(Ph.ArrowLeft, "Back") }
      TextButton({ renaming = name }, Modifier.weight(1f), enabled = pdf == null) {
        Text(name, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onBackground,
          style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
      }
      TextButton({ jumping = "" }) { Text("${page.first}/${page.second}") }
      IconButton({ view?.undo() }) { Icon(Ph.ArrowCounterClockwise, "Undo") }
      Box {
        IconButton({ more = true }) { Icon(Ph.DotsThreeVertical, "More") }
        DropdownMenu(more, { more = false }) {
          @Composable
          fun item(label: String, run: () -> Unit) = DropdownMenuItem({ Text(label) }, {
            more = false
            run()
          })
          if (pdf != null) {
            item("Pages") { thumbnails = true }
            if (Build.VERSION.SDK_INT >= 35) item("Search") { searching = true }
            if (found.isNotEmpty()) item("Clear search") { found = emptyMap() }
            item("View") { views = true }
            item("Export a copy") { save.launch("$name (marked).pdf") }
          } else {
            item("Paper: " + if (paper < 0) "change" else PAPERS[paper]) { view?.let { paper = (it.paper + 1) % PAPERS.size } }
            item(if (endless == true) "Fixed pages" else "Infinite canvas") { endless = !(endless ?: false) }
            item("Previous page") { view?.turn(-1) }
            item("Next page") { view?.turn(1) }
          }
          if (tablet) item(if (media) "Hide media" else "Media") { media = !media }
          item("Move to Trash") { deleting = true }
        }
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
    }
    SplitView(
      media, Modifier.weight(1f).fillMaxWidth(),
      panel = {
        MediaPanel(
          play, { play = null },
          onStamp = { view?.stickyHere(it); toast(context, "Timestamp added as a sticky note") },
          onFrame = { data, w, h ->
            tool = LASSO
            view?.addImage(data, w, h)
          },
          onClose = { media = false },
          onPlaying = { playing = it },
        )
      },
    ) {
    AndroidView(
      factory = { ctx ->
        HandView(ctx, file, pdf, { toast(ctx, it) }) { at, of -> page = at to of }.also {
          view = it
          endless = it.endless
          it.onSticky = { note -> sticky = note }
          it.onSelected = { any -> selected = any }
          reveal?.let(it::reveal)
          if (start >= 0) it.go(start)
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
      modifier = Modifier.fillMaxSize().clipToBounds(),
    )
    }
    if (selected) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
      TextButton({ view?.deleteSelected() }) { Text("Delete selection") }
      TextButton({ view?.resizeSelected(1.2f) }) { Text("Bigger") }
      TextButton({ view?.resizeSelected(1f / 1.2f) }) { Text("Smaller") }
      TextButton({ pen = (pen + 1) % PENS.size; view?.recolorSelected(PENS[pen].second.toInt()) }) { Text("Recolour") }
    }
    if (tool == PEN || tool == MARKER) Row(Modifier.padding(horizontal = 8.dp)) {
      val colors = if (tool == PEN) PENS else MARKERS
      TextButton({ if (tool == PEN) pen = (pen + 1) % PENS.size else marker = (marker + 1) % MARKERS.size }) {
        Text("Colour: " + colors[if (tool == PEN) pen else marker].first)
      }
      TextButton({ thick = (thick + 1) % 3 }) { Text(listOf("Fine", "Medium", "Thick")[thick]) }
    }
    Row(
      Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      val tools = buildList {
        add("Pen" to PEN)
        add("Highlighter" to MARKER)
        if (pdf != null && Build.VERSION.SDK_INT >= 35) add("Text highlight" to TEXT)
        add("Eraser" to 2)
        if (tablet) addAll(listOf("Sticky note" to STICKY, "Text box" to TEXTBOX, "Tape" to TAPE, "Lasso" to LASSO))
      }
      tools.forEach { (label, id) -> com.example.ui.components.LumenChip(label, tool == id, { tool = id }) }
      if (tablet) com.example.ui.components.LumenChip("Image", false, { pick.launch("image/*") })
    }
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
    var lines by remember(note.id) { mutableStateOf(note.lines) }
    fun done() {
      // An empty note is dropped.
      val next = note.copy(text = text, open = open, lines = lines)
      if (text.isBlank() && lines.isEmpty()) view?.remove(note)
      else if (next != note) view?.keep(next)
      sticky = null
    }
    AlertDialog(
      onDismissRequest = ::done,
      title = { Text(if (note.plain) "Text box" else "Sticky note") },
      text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
          OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 260.dp))
          val on = playing
          val time = TYPED_TIME.find(labels(text).takeIf { mediaRef(text) == null }.orEmpty())?.value
          if (on != null && time != null) TextButton({
            text = text.replaceFirst(time, timeLink(time, on))
          }) { Text("Link $time to ${if (on.video) "video" else "song"}") }
          val moment = mediaRef(text)
          if (moment != null && tablet) TextButton({
            play = moment
            media = true
            done()
          }) { Text("Play from ${clock(moment.ms)}") }
          if (!note.plain) {
          WritingPad(lines) { lines = it }
          FilterChip(open, { open = !open }, { Text("Show text on page") })
          TextButton({
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Sticky link", "[[$name#^${note.id}]]"))
            toast(context, "Link copied. Paste it into a note.")
          }, enabled = text.isNotBlank() || lines.isNotEmpty()) { Text("Copy link") }
          }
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
    title = { Text("Move to Trash?") },
    text = { Text("You can restore it from Trash in the library.") },
    confirmButton = {
      TextButton({
        view?.close()
        LibraryFiles.trash(context, pdf ?: File(file.parentFile, "$name.$INK"))
        onBack()
      }) { Text("Move to Trash") }
    },
    dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } },
  )
}

/** Handwriting inside a sticky note, saved in page points: 150 wide, 100 tall. */
@Composable
private fun WritingPad(lines: List<List<Float>>, onChange: (List<List<Float>>) -> Unit) {
  var current by remember { mutableStateOf<List<Float>>(emptyList()) }
  val saved by rememberUpdatedState(lines)
  val ink = MaterialTheme.colorScheme.onSurface
  Canvas(
    Modifier.padding(vertical = 8.dp).fillMaxWidth().aspectRatio(1.5f)
      .border(1.dp, MaterialTheme.colorScheme.outline)
      .clipToBounds()
      .pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown()
          down.consume()
          val scale = size.width / 150f
          current = listOf(down.position.x / scale, down.position.y / scale)
          drag(down.id) {
            it.consume()
            current = current + listOf(
              (it.position.x / scale).coerceIn(0f, 150f), (it.position.y / scale).coerceIn(0f, 100f),
            )
          }
          if (current.size >= 4) onChange(saved + listOf(current))
          current = emptyList()
        }
      },
  ) {
    val scale = size.width / 150f
    (lines + listOf(current)).forEach { line ->
      for (i in 2 until line.size step 2) {
        drawLine(ink, Offset(line[i - 2] * scale, line[i - 1] * scale), Offset(line[i] * scale, line[i + 1] * scale), 2.dp.toPx())
      }
    }
  }
  Row {
    TextButton({ onChange(lines.dropLast(1)) }, enabled = lines.isNotEmpty()) { Text("Undo line") }
    TextButton({ onChange(emptyList()) }, enabled = lines.isNotEmpty()) { Text("Clear writing") }
  }
}

/** The picture turned upright, at most 1200 pixels a side, as JPEG text with its size. */
private fun loadPicture(context: Context, uri: Uri): Triple<String, Int, Int>? = runCatching {
  fun open() = context.contentResolver.openInputStream(uri)!!
  val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
  open().use { BitmapFactory.decodeStream(it, null, bounds) }
  var sample = 1
  while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1200) sample *= 2
  val raw = open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }!!
  val turn = open().use {
    when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)) {
      ExifInterface.ORIENTATION_ROTATE_90 -> 90f
      ExifInterface.ORIENTATION_ROTATE_180 -> 180f
      ExifInterface.ORIENTATION_ROTATE_270 -> 270f
      else -> 0f
    }
  }
  val upright = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(turn) }, true)
  // JPEG has no transparency, so see-through areas are made white.
  val flat = Bitmap.createBitmap(upright.width, upright.height, Bitmap.Config.ARGB_8888)
  android.graphics.Canvas(flat).apply {
    drawColor(android.graphics.Color.WHITE)
    drawBitmap(upright, 0f, 0f, null)
  }
  val out = ByteArrayOutputStream()
  flat.compress(Bitmap.CompressFormat.JPEG, 85, out)
  Triple(Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP), flat.width, flat.height)
}.getOrNull()

private fun toast(context: Context, message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
