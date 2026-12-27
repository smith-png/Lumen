package com.example.notes

import android.content.Context
import android.os.Build
import android.os.Environment
import android.util.AtomicFile
import java.io.File
import org.json.JSONObject

const val ARCHIVE = ".archive"
const val TRASH = ".trash"
const val RECENT = ".recent"
const val INK = "ink"

/** Notes are plain .md files. A folder is a label; archive and trash are hidden folders. */
object NoteStore {
  private fun private(context: Context) = File(context.getExternalFilesDir(null) ?: context.filesDir, "notes")

  /** Documents/Lumen Notes with all-files access, otherwise inside the app. */
  fun root(context: Context): File {
    val own = private(context)
    if (Build.VERSION.SDK_INT < 30 || !Environment.isExternalStorageManager()) return own.apply { mkdirs() }
    val shared = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Lumen Notes")
    shared.mkdirs()
    // Move notes written before access was granted; never overwrite.
    own.walkTopDown().filter { it.isFile && (it.extension == "md" || it.extension == INK || it.extension == "pdf") }.toList().forEach {
      val target = free(File(shared, it.relativeTo(own).path))
      if (runCatching { it.copyTo(target) }.isSuccess) it.delete()
    }
    return shared
  }

  fun all(context: Context): List<File> =
    root(context).walkTopDown().filter { it.isFile && it.extension == "md" }.sortedByDescending { it.lastModified() }.toList()

  fun handwritten(context: Context): List<File> =
    root(context).walkTopDown().filter { it.isFile && it.extension == INK }.sortedByDescending { it.lastModified() }.toList()

  fun pdfs(context: Context): List<File> =
    root(context).walkTopDown().filter { it.isFile && it.extension == "pdf" }.sortedByDescending { it.lastModified() }.toList()

  /** The first path based on [wanted] that no file uses yet. */
  fun free(wanted: File): File {
    var file = wanted
    var n = 2
    while (file.exists()) file = File(wanted.parentFile, "${wanted.nameWithoutExtension} ${n++}.${wanted.extension}")
    return file
  }

  fun clean(name: String) = name.replace(Regex("[\\\\/:*?\"<>|#\\[\\]\\n]"), " ").trim().trimStart('.').take(80)

  fun write(file: File, text: String) {
    file.parentFile?.mkdirs()
    val atomic = AtomicFile(file)
    val stream = atomic.startWrite()
    try {
      stream.write(text.toByteArray())
      atomic.finishWrite(stream)
    } catch (e: Exception) {
      atomic.failWrite(stream)
    }
  }

  fun move(file: File, folder: File): File {
    folder.mkdirs()
    val target = free(File(folder, file.name))
    return if (file.renameTo(target)) target else file
  }

  fun prefs(context: Context) = context.getSharedPreferences("lumen_notes", Context.MODE_PRIVATE)

  fun pins(context: Context): Set<String> = prefs(context).getStringSet("pins", null).orEmpty().toSet()

  private fun key(context: Context, file: File) = file.relativeTo(root(context)).path

  fun togglePin(context: Context, file: File) {
    val pins = pins(context)
    val key = key(context, file)
    prefs(context).edit().putStringSet("pins", if (key in pins) pins - key else pins + key).apply()
  }

  /** Opened notes, newest first. */
  fun recents(context: Context): List<String> =
    prefs(context).getString("recents", "").orEmpty().split('\n').filter { it.isNotEmpty() }

  private fun saveRecents(context: Context, keys: List<String>) =
    prefs(context).edit().putString("recents", keys.distinct().take(20).joinToString("\n")).apply()

  fun opened(context: Context, file: File) = saveRecents(context, listOf(key(context, file)) + recents(context))

  /** Keeps a pin and a recent entry on a note that was renamed or moved. */
  fun relink(context: Context, old: File, new: File) {
    saveRecents(context, recents(context).map { if (it == key(context, old)) key(context, new) else it })
    val pins = pins(context)
    val from = key(context, old)
    if (from in pins) prefs(context).edit().putStringSet("pins", pins - from + key(context, new)).apply()
  }

  private fun linkTo(name: String) = Regex("\\[\\[" + Regex.escape(name) + "(?=[\\]|#])", RegexOption.IGNORE_CASE)

  fun linksTo(text: String, name: String) = linkTo(name).containsMatchIn(text)

  fun relinkText(text: String, old: String, new: String) = linkTo(old).replace(text) { "[[$new" }

  /** The note a [[link]] points at; trashed notes don't count. */
  fun find(context: Context, name: String): File? =
    all(context).firstOrNull { it.parentFile?.name != TRASH && it.nameWithoutExtension.equals(name, true) }

  /** The handwritten note or PDF holding a sticky note. Found by id, so renames don't break links. */
  fun sticky(context: Context, id: String): File? {
    val ink = handwritten(context).firstOrNull {
      it.parentFile?.name != TRASH && it.readText().contains("\"id\":\"$id\"")
    } ?: return null
    val pdf = File(ink.parentFile, "${ink.nameWithoutExtension}.pdf")
    return if (pdf.exists()) pdf else ink
  }

  /** Rewrites links after a rename, unless another note still has the old name. */
  fun renameLinks(context: Context, old: String, new: String): Boolean {
    if (find(context, old) != null) return false
    all(context).forEach {
      val text = it.readText()
      val changed = relinkText(text, old, new)
      if (changed != text) write(it, changed)
    }
    return true
  }

  fun export(context: Context): JSONObject {
    val base = root(context)
    return JSONObject().apply {
      (all(context) + handwritten(context)).forEach { put(it.relativeTo(base).path, it.readText()) }
      Cards.export(context)?.let { put("cards.json", it) }
    }
  }

  /** Restores without overwriting a note that differs, and refuses paths outside the folder. */
  fun restore(context: Context, notes: JSONObject) {
    val base = root(context).canonicalFile
    notes.optString("cards.json").takeIf { it.isNotEmpty() }?.let { Cards.restore(context, it) }
    notes.keys().forEach { path ->
      val target = File(base, path).canonicalFile
      if (!target.path.startsWith(base.path + File.separator) || (target.extension != "md" && target.extension != INK)) return@forEach
      val text = notes.getString(path)
      if (target.exists() && target.readText() == text) return@forEach
      write(free(target), text)
    }
  }
}
