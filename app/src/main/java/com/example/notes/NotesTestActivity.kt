package com.example.notes

import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.icons.Ph
import com.example.ui.theme.LumenTheme

/** Keeps one page open at a time, and closes it before the document. */
private class PdfSession(private val renderer: PdfRenderer) {
  val pageCount = renderer.pageCount
  private var page: PdfRenderer.Page? = null

  fun open(index: Int): PdfRenderer.Page? {
    page?.close()
    page = null
    if (index !in 0 until pageCount) return null
    return renderer.openPage(index).also { page = it }
  }

  fun close() {
    page?.close()
    page = null
    renderer.close()
  }
}

/** Batch 0 risk test: open a PDF, snap a highlight to text, write with the stylus. */
class NotesTestActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      LumenTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
          TestScreen(onBack = ::finish)
        }
      }
    }
  }
}

@Composable
private fun TestScreen(onBack: () -> Unit) {
  val context = LocalContext.current
  var uri by rememberSaveable { mutableStateOf<String?>(null) }
  var index by rememberSaveable { mutableIntStateOf(0) }
  var highlight by rememberSaveable { mutableStateOf(false) }
  var status by remember { mutableStateOf("Open a PDF. The pen needs the stylus; highlight also works with a finger.") }
  var document by remember { mutableStateOf<PdfSession?>(null) }
  var layout by remember { mutableStateOf<InkPageLayout?>(null) }

  val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
    if (picked != null) {
      layout?.clearDocument()
      index = 0
      uri = picked.toString()
    }
  }

  DisposableEffect(uri) {
    val opened = uri?.let { address ->
      runCatching {
        context.contentResolver.openFileDescriptor(Uri.parse(address), "r")?.let { PdfSession(PdfRenderer(it)) }
      }.getOrNull()
    }
    if (uri != null && opened == null) status = "Could not open this PDF. It may be password protected."
    document = opened
    onDispose {
      layout?.showPage(null, 0)
      document = null
      opened?.close()
    }
  }

  val view = layout
  val pdf = document
  DisposableEffect(view, pdf, index) {
    view?.showPage(pdf?.open(index), index)
    onDispose { view?.showPage(null, index) }
  }

  Column(Modifier.fillMaxSize().systemBarsPadding()) {
    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
      IconButton(onBack) { Icon(Ph.ArrowLeft, "Back") }
      Text("Notes test", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
      TextButton({ picker.launch(arrayOf("application/pdf")) }) { Text("Open PDF") }
    }
    Row(
      Modifier.fillMaxWidth().padding(horizontal = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FilterChip(!highlight, { highlight = false }, { Text("Pen") })
      FilterChip(highlight, { highlight = true }, { Text("Highlight") })
      TextButton({ layout?.undo() }) { Text("Undo") }
      Spacer(Modifier.weight(1f))
      TextButton({ index-- }, enabled = index > 0) { Text("Prev") }
      Text(if (pdf == null) "-" else "${index + 1}/${pdf.pageCount}")
      TextButton({ index++ }, enabled = pdf != null && index < pdf.pageCount - 1) { Text("Next") }
    }
    Text(status, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp), maxLines = 2)
    AndroidView(
      factory = { InkPageLayout(it) { message -> status = message }.also { created -> layout = created } },
      update = { it.highlightMode = highlight },
      modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
    )
  }
}
