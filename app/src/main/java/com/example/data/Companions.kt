package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.example.model.MediaItem
import com.example.model.VideoItem
import java.io.File

/** Subtitle and lyrics files from the folder the user picked, matched by file name. */
object Companions {
    private val subtitleTypes = listOf("srt", "vtt", "ass", "ssa")

    private fun prefs(context: Context) = context.getSharedPreferences("lumen_folders", Context.MODE_PRIVATE)

    fun setFolder(context: Context, uri: Uri) = prefs(context).edit().putString("companion", uri.toString()).apply()

    fun hidden(context: Context): Set<String> = prefs(context).getStringSet("hidden", emptySet()).orEmpty()

    fun hide(context: Context, bucketId: Long, name: String) =
        prefs(context).edit()
            .putStringSet("hidden", hidden(context) + bucketId.toString())
            .putString("hidden_name_$bucketId", name)
            .apply()

    fun unhide(context: Context, id: String) =
        prefs(context).edit()
            .putStringSet("hidden", hidden(context) - id)
            .remove("hidden_name_$id")
            .apply()

    /** The folder's saved name. Folders hidden by older versions are looked up in the media index. */
    fun hiddenName(context: Context, id: String): String =
        prefs(context).getString("hidden_name_$id", null) ?: runCatching {
            context.contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                arrayOf("bucket_display_name"), "bucket_id = ?", arrayOf(id), null,
            )?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: "Folder $id"

    fun showAll(context: Context) = prefs(context).edit().remove("hidden").apply()

    /** Lower-case file name to document, up to three folders deep. */
    private fun index(context: Context): Map<String, Uri> = runCatching {
        val tree = Uri.parse(prefs(context).getString("companion", null) ?: return@runCatching emptyMap<String, Uri>())
        val found = HashMap<String, Uri>()
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        fun walk(id: String, depth: Int) {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)
            context.contentResolver.query(children, columns, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val child = c.getString(0)
                    val name = c.getString(1) ?: continue
                    if (c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (depth < 3) walk(child, depth + 1)
                    } else {
                        found[name.lowercase()] = DocumentsContract.buildDocumentUriUsingTree(tree, child)
                    }
                }
            }
        }
        walk(DocumentsContract.getTreeDocumentId(tree), 1)
        found
    }.getOrDefault(emptyMap())

    /** Copies matching subtitles to where the player already looks. Never replaces a saved one. */
    fun attachSubtitles(context: Context, items: List<MediaItem>) {
        val videos = items.filterIsInstance<VideoItem>().filter { video ->
            subtitleTypes.none { File(context.filesDir, "subtitle_${video.id}.$it").exists() }
        }
        if (videos.isEmpty()) return
        val files = index(context)
        if (files.isEmpty()) return
        videos.forEach { video ->
            val base = video.displayName.substringBeforeLast('.').lowercase()
            val name = subtitleTypes.flatMap { listOf("$base.$it", "$base.en.$it") }
                .firstOrNull { it in files } ?: return@forEach
            val target = File(context.filesDir, "subtitle_${video.id}.${name.substringAfterLast('.')}")
            runCatching {
                context.contentResolver.openInputStream(files.getValue(name))?.use { input ->
                    target.outputStream().use { input.copyTo(it) }
                }
            }
        }
    }

    /** Timed lines from a .lrc file named like the track. */
    fun lyrics(context: Context, displayName: String): List<Pair<Long, String>> = runCatching {
        val name = displayName.substringBeforeLast('.').lowercase() + ".lrc"
        val uri = index(context)[name] ?: return@runCatching emptyList<Pair<Long, String>>()
        val text = context.contentResolver.openInputStream(uri)?.use { it.reader().readText() }.orEmpty()
        val tag = Regex("\\[(\\d{1,3}):(\\d{1,2}(?:\\.\\d{1,3})?)\\]")
        text.lines().flatMap { line ->
            val words = line.replace(tag, "").trim()
            tag.findAll(line).map {
                val ms = it.groupValues[1].toLong() * 60_000 + (it.groupValues[2].toDouble() * 1000).toLong()
                ms to words
            }.toList()
        }.sortedBy { it.first }
    }.getOrDefault(emptyList())
}
