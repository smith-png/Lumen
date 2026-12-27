package com.example.notes

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.ui.icons.Ph
import com.example.ui.theme.LumenTheme
import java.io.File

/** Cards due today, the digest of highlights and sticky notes, and all cards. */
class ReviewActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      LumenTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Review(::finish) }
      }
    }
  }
}

private fun openSource(context: Context, file: File, page: Int) {
  if (!file.exists()) {
    android.widget.Toast.makeText(context, "That note has moved or was deleted", android.widget.Toast.LENGTH_SHORT).show()
    return
  }
  val intent = if (file.extension == "md") Intent(context, NotesActivity::class.java).putExtra("open", file.path)
  else Intent(context, HandActivity::class.java).putExtra("file", file.path).putExtra("page", page)
  context.startActivity(intent)
}

/** The folder a note sits in is its subject. */
private fun subject(context: Context, file: File): String =
  file.parentFile?.takeIf { it != NoteStore.root(context) }?.name ?: "All notes"

@Composable
private fun Review(onBack: () -> Unit) {
  val context = LocalContext.current
  var tab by remember { mutableIntStateOf(0) }
  var version by remember { mutableIntStateOf(0) }
  var shown by remember { mutableStateOf<String?>(null) }
  var making by remember { mutableStateOf<Clip?>(null) }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { version++ }
  val cards = remember(version) { Cards.all(context) }
  val clips = remember(version) { Cards.clips(context).sortedBy { subject(context, it.file) + "/" + it.file.name } }
  val due = cards.filter { it.due <= Cards.today() }.sortedBy { it.due }
  val root = remember(version) { NoteStore.root(context) }

  Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 16.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      IconButton(onBack) { Icon(Ph.ArrowLeft, "Back") }
      listOf("Due (${due.size})", "Digest", "All cards").forEachIndexed { i, label ->
        FilterChip(tab == i, { tab = i }, { Text(label) })
      }
    }
    when (tab) {
      0 -> {
        val card = due.firstOrNull()
        if (card == null) Text("Nothing to review today. Make cards from the digest.", Modifier.padding(24.dp))
        else Column(Modifier.widthIn(max = 720.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
          Text(card.front, style = MaterialTheme.typography.headlineSmall)
          if (shown == card.id) {
            Text(card.back, style = MaterialTheme.typography.bodyLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              listOf("Again", "Good", "Easy").forEachIndexed { answer, label ->
                Button({
                  Cards.answer(context, card, answer)
                  shown = null
                  version++
                }) { Text(label) }
              }
            }
          } else Button({ shown = card.id }) { Text("Show answer") }
          TextButton({ openSource(context, File(root, card.source), card.page) }) { Text("Open where it came from") }
        }
      }
      1 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (clips.isEmpty()) item { Text("No highlights or sticky notes yet", Modifier.padding(24.dp)) }
        items(clips.size) { i ->
          val clip = clips[i]
          val heading = "${subject(context, clip.file)} · ${clip.file.nameWithoutExtension}"
          OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
              Text(
                "$heading · page ${clip.page + 1} · ${if (clip.highlight) "highlight" else "sticky note"}",
                style = MaterialTheme.typography.labelMedium,
              )
              Text(clip.text)
              Row {
                TextButton({ openSource(context, clip.file, clip.page) }) { Text("Open") }
                TextButton({ making = clip }) { Text("Make card") }
              }
            }
          }
        }
      }
      else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(cards.size) { i ->
          val card = cards[i]
          OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
              Text(card.front, style = MaterialTheme.typography.titleMedium)
              Text(card.back)
              Row {
                TextButton({ openSource(context, File(root, card.source), card.page) }) { Text("Open") }
                TextButton({
                  Cards.delete(context, card)
                  version++
                }) { Text("Delete card") }
              }
            }
          }
        }
      }
    }
  }
  making?.let { clip ->
    CardDialog(clip.text, clip.file, clip.page) {
      making = null
      version++
    }
  }
}
