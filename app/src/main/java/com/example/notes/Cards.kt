package com.example.notes

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import java.io.File
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

/**
 * A flashcard. [source] is the note or PDF it came from, relative to the notes folder, and
 * [page] the page there. [due] is a day number.
 */
data class FlashCard(
  val id: String,
  val front: String,
  val back: String,
  val source: String,
  val page: Int = 0,
  val gap: Int = 0,
  val due: Long = 0,
)

/** A highlight or sticky note found in a note. */
data class Clip(val file: File, val page: Int, val text: String, val highlight: Boolean)

object Cards {
  private fun store(context: Context) = File(NoteStore.root(context), "cards.json")

  private fun json(card: FlashCard) = JSONObject().put("id", card.id).put("front", card.front).put("back", card.back)
    .put("source", card.source).put("page", card.page).put("gap", card.gap).put("due", card.due)

  private fun parse(array: JSONArray): List<FlashCard> = (0 until array.length()).map {
    val o = array.getJSONObject(it)
    FlashCard(
      o.getString("id"), o.getString("front"), o.getString("back"), o.optString("source"),
      o.optInt("page"), o.optInt("gap"), o.optLong("due"),
    )
  }

  /** Null when the file exists but can't be read, so it is never overwritten. */
  private fun read(context: Context): List<FlashCard>? {
    val file = store(context)
    if (!file.exists()) return emptyList()
    return runCatching { parse(JSONArray(file.readText())) }.getOrNull()
  }

  fun all(context: Context): List<FlashCard> = read(context).orEmpty()

  private fun write(context: Context, cards: List<FlashCard>) =
    NoteStore.write(store(context), JSONArray().also { array -> cards.forEach { array.put(json(it)) } }.toString())

  fun add(context: Context, front: String, back: String, source: File, page: Int) {
    val cards = read(context) ?: return
    val path = source.relativeTo(NoteStore.root(context)).path
    val card = FlashCard(java.util.UUID.randomUUID().toString(), front, back, path, page, due = today())
    write(context, cards + card)
  }

  fun answer(context: Context, card: FlashCard, answer: Int) {
    val cards = read(context) ?: return
    val gap = nextGap(card.gap, answer)
    write(context, cards.map { if (it.id == card.id) card.copy(gap = gap, due = today() + gap) else it })
  }

  /** Keeps cards pointing at a file that moved. */
  fun relink(context: Context, old: File, new: File) {
    val cards = read(context) ?: return
    val root = NoteStore.root(context)
    val from = old.relativeTo(root).path
    if (cards.none { it.source == from }) return
    write(context, cards.map { if (it.source == from) it.copy(source = new.relativeTo(root).path) else it })
  }

  fun delete(context: Context, card: FlashCard) {
    val cards = read(context) ?: return
    write(context, cards.filter { it.id != card.id })
  }

  fun today(): Long = LocalDate.now().toEpochDay()

  fun export(context: Context): String? = store(context).takeIf { it.exists() }?.readText()

  /** Adds cards from a backup; a card already here keeps its progress. */
  fun restore(context: Context, text: String) {
    val cards = read(context) ?: return
    val have = cards.map { it.id }.toSet()
    val more = runCatching { parse(JSONArray(text)) }.getOrNull() ?: return
    write(context, cards + more.filter { it.id !in have })
  }

  /** Every highlight and sticky note, for the digest. */
  fun clips(context: Context): List<Clip> = NoteStore.handwritten(context)
    .filter { it.parentFile?.name != TRASH }
    .flatMap { ink ->
      val pdf = File(ink.parentFile, "${ink.nameWithoutExtension}.pdf")
      val source = if (pdf.exists()) pdf else ink
      runCatching {
        val pages = JSONObject(ink.readText()).getJSONArray("pages")
        (0 until pages.length()).flatMap { page ->
          val marks = pages.getJSONArray(page)
          (0 until marks.length()).mapNotNull {
            val mark = marks.getJSONObject(it)
            val text = labels(mark.optString("text")).trim()
            val tool = mark.getInt("tool")
            val sticky = tool == STICKY && !mark.optBoolean("plain")
            if (text.isEmpty() || (tool != TEXT && !sticky)) null else Clip(source, page, text, tool == TEXT)
          }
        }
      }.getOrDefault(emptyList())
    }
}

/** Asks for the two sides of a new card. */
@Composable
fun CardDialog(back: String, source: File, page: Int, onClose: () -> Unit) {
  val context = androidx.compose.ui.platform.LocalContext.current
  var question by remember { mutableStateOf("") }
  var answer by remember { mutableStateOf(back) }
  AlertDialog(
    onDismissRequest = onClose,
    title = { Text("New flashcard") },
    text = {
      Column {
        OutlinedTextField(question, { question = it }, Modifier.fillMaxWidth(), label = { Text("Question") })
        OutlinedTextField(answer, { answer = it }, Modifier.fillMaxWidth(), label = { Text("Answer") }, maxLines = 6)
      }
    },
    confirmButton = {
      TextButton({
        Cards.add(context, question.trim(), answer.trim(), source, page)
        onClose()
      }, enabled = question.isNotBlank() && answer.isNotBlank()) { Text("Save") }
    },
    dismissButton = { TextButton(onClose) { Text("Cancel") } },
  )
}
