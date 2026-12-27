package com.example.notes

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Its own reader for background work. The lock stops it closing in the middle of a page. */
private class Reader(file: File) {
  private val renderer = PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY))
  private var closed = false
  val count = renderer.pageCount

  @Synchronized
  fun thumbnail(number: Int): Bitmap? {
    if (closed) return null
    return renderer.openPage(number).use { page ->
      val tall = (240f * page.height / page.width).toInt().coerceIn(1, 600)
      Bitmap.createBitmap(240, tall, Bitmap.Config.ARGB_8888).also {
        it.eraseColor(Color.WHITE)
        page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
      }
    }
  }

  @RequiresApi(35)
  @Synchronized
  fun find(number: Int, query: String): List<RectF> {
    if (closed) return emptyList()
    return renderer.openPage(number).use { page -> page.searchText(query).flatMap { it.bounds }.map { RectF(it) } }
  }

  @Synchronized
  fun close() {
    if (!closed) renderer.close()
    closed = true
  }
}

@Composable
private fun rememberReader(file: File): Reader? {
  val reader = remember(file) { runCatching { Reader(file) }.getOrNull() }
  DisposableEffect(reader) { onDispose { reader?.close() } }
  return reader
}

/** A grid of every page; tap one to go there. */
@Composable
fun ThumbnailsDialog(file: File, current: Int, onPick: (Int) -> Unit, onClose: () -> Unit) {
  val reader = rememberReader(file)
  AlertDialog(
    onDismissRequest = onClose,
    title = { Text("Pages") },
    text = {
      LazyVerticalGrid(
        GridCells.Adaptive(110.dp),
        Modifier.height(480.dp),
        rememberLazyGridState(current),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(reader?.count ?: 0) { number ->
          val picture by produceState<Bitmap?>(null, reader, number) {
            value = withContext(Dispatchers.IO) { reader?.thumbnail(number) }
          }
          Column(Modifier.clickable { onPick(number) }, horizontalAlignment = Alignment.CenterHorizontally) {
            val shown = picture
            if (shown != null) Image(shown.asImageBitmap(), "Page ${number + 1}", Modifier.fillMaxWidth())
            else Spacer(Modifier.height(150.dp))
            Text(
              "${number + 1}",
              color = if (number == current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }
    },
    confirmButton = { TextButton(onClose) { Text("Close") } },
  )
}

/** Searches the whole PDF; [onFound] gets the matching boxes for every page. */
@RequiresApi(35)
@Composable
fun SearchDialog(
  file: File,
  onFound: (Map<Int, List<RectF>>) -> Unit,
  onPick: (Int) -> Unit,
  onClose: () -> Unit,
) {
  val reader = rememberReader(file)
  val scope = rememberCoroutineScope()
  var query by remember { mutableStateOf("") }
  var results by remember { mutableStateOf<Map<Int, List<RectF>>>(emptyMap()) }
  var status by remember { mutableStateOf("") }
  var job by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

  AlertDialog(
    onDismissRequest = onClose,
    title = { Text("Search this PDF") },
    text = {
      Column {
        OutlinedTextField(query, { query = it }, singleLine = true)
        TextButton({
          val wanted = query.trim()
          if (wanted.isEmpty() || reader == null) return@TextButton
          job?.cancel()
          job = scope.launch {
            status = "Searching..."
            results = withContext(Dispatchers.IO) {
              buildMap {
                for (number in 0 until reader.count) {
                  ensureActive()
                  val boxes = reader.find(number, wanted)
                  if (boxes.isNotEmpty()) put(number, boxes)
                }
              }
            }
            status = if (results.isEmpty()) "Nothing found. Scanned pages have no text." else "${results.size} pages"
            onFound(results)
          }
        }) { Text("Search") }
        Text(status)
        LazyColumn(Modifier.height(300.dp)) {
          results.forEach { (number, boxes) ->
            item {
              TextButton({ onPick(number) }) { Text("Page ${number + 1} (${boxes.size})") }
            }
          }
        }
      }
    },
    confirmButton = { TextButton(onClose) { Text("Close") } },
  )
}
