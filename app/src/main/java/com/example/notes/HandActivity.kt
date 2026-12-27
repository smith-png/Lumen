package com.example.notes

import android.os.Bundle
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

/** Full-screen handwriting. The file path arrives in the "file" extra. */
class HandActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val path = intent.getStringExtra("file") ?: return finish()
    setContent {
      LumenTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
          HandScreen(File(path), ::finish)
        }
      }
    }
  }
}

@Composable
private fun HandScreen(file: File, onBack: () -> Unit) {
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

  Column(Modifier.fillMaxSize().systemBarsPadding()) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      IconButton(onBack) { Icon(Ph.ArrowLeft, "Back") }
      TextButton({ renaming = name }) { Text(name) }
      listOf("Pen", "Highlighter", "Eraser").forEachIndexed { i, name ->
        FilterChip(tool == i, { tool = i }, { Text(name) })
      }
      if (tool != ERASER) {
        val colors = if (tool == PEN) PENS else MARKERS
        val chosen = if (tool == PEN) pen else marker
        TextButton({ if (tool == PEN) pen = (pen + 1) % PENS.size else marker = (marker + 1) % MARKERS.size }) {
          Text(colors[chosen].first)
        }
        TextButton({ thick = (thick + 1) % 3 }) { Text(listOf("Fine", "Medium", "Thick")[thick]) }
      }
      TextButton({ view?.undo() }) { Text("Undo") }
      TextButton({ view?.let { paper = (it.paper + 1) % PAPERS.size } }) {
        Text(if (paper < 0) "Paper" else PAPERS[paper])
      }
      TextButton({ view?.turn(-1) }) { Text("Prev") }
      Text("${page.first}/${page.second}")
      TextButton({ view?.turn(1) }) { Text("Next") }
      TextButton({ deleting = true }) { Text("Delete") }
    }
    AndroidView(
      factory = { context -> HandView(context, file) { at, of -> page = at to of }.also { view = it } },
      update = {
        it.tool = tool
        it.color = (if (tool == MARKER) MARKERS[marker] else PENS[pen]).second.toInt()
        it.width2 = if (tool == MARKER) listOf(8f, 14f, 22f)[thick] else listOf(1.2f, 2f, 3.5f)[thick]
        if (paper >= 0) it.paper = paper
      },
      modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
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
    text = { Text("It is removed for good, with all its pages.") },
    confirmButton = {
      TextButton({
        view?.delete()
        onBack()
      }) { Text("Delete") }
    },
    dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } },
  )
}
