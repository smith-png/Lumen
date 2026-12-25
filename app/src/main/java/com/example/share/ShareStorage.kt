package com.example.share

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.annotation.RequiresApi

data class SharedFile(
    val uri: Uri,
    val name: String,
    val size: Long,
    val mime: String,
    val modified: Long = 0,
)

/** Name, size and type of a picked file, or null if its size can't be known. */
internal fun describe(context: Context, uri: Uri): SharedFile? = runCatching {
    var name: String? = null
    var size = -1L
    var modified = 0L
    context.contentResolver.query(uri, null, null, null, null)?.use {
        if (it.moveToFirst()) {
            fun column(key: String) = it.getColumnIndex(key).takeIf { i -> i >= 0 && !it.isNull(i) }
            name = column(OpenableColumns.DISPLAY_NAME)?.let { i -> it.getString(i) }
            column(OpenableColumns.SIZE)?.let { i -> size = it.getLong(i) }
            (column("last_modified") ?: column("date_modified"))?.let { i -> modified = it.getLong(i) }
        }
    }
    if (size < 0) size = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
    if (size < 0) return null
    val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
    SharedFile(uri, safeName(name ?: "file"), size, mime, modified)
}.getOrNull()

/** A name from another device never carries a path. */
internal fun safeName(name: String): String {
    val last = name.substringAfterLast('/').substringAfterLast('\\')
        .filter { it >= ' ' && it !in "\"*:<>?|" }.trim().trimStart('.')
    if (last.isEmpty()) return "file"
    val ext = last.substringAfterLast('.', "").take(12)
    val base = if (ext.isEmpty()) last else last.substringBeforeLast('.')
    val short = base.take(60)
    return if (ext.isEmpty()) short else "$short.$ext"
}

internal fun freeBytes(): Long = StatFs(Environment.getExternalStorageDirectory().path).availableBytes

/** A file being received. It stays hidden until [publish]. */
@RequiresApi(29)
internal class IncomingFile private constructor(private val context: Context, val uri: Uri, val mime: String) {
    /** Bytes already saved; 0 if the file is gone. */
    fun length(): Long = runCatching {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize }
    }.getOrNull() ?: 0L

    fun read() = context.contentResolver.openInputStream(uri) ?: throw ShareException("Couldn't read the partial file")

    fun open(append: Boolean) = context.contentResolver.openOutputStream(uri, if (append) "wa" else "w")
        ?: throw ShareException("Couldn't save the file")

    fun publish() {
        context.contentResolver.update(
            uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null,
        )
    }

    fun discard() {
        runCatching { context.contentResolver.delete(uri, null, null) }
    }

    companion object {
        private fun typeOf(name: String, fallback: String) = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: fallback

        fun at(context: Context, uri: Uri, name: String, mime: String) =
            IncomingFile(context, uri, typeOf(name, mime))

        fun create(context: Context, name: String, mime: String): IncomingFile {
            val type = typeOf(name, mime)
            val volume = MediaStore.VOLUME_EXTERNAL_PRIMARY
            fun insert(collection: Uri, folder: String): Uri? = runCatching {
                context.contentResolver.insert(
                    collection,
                    ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                        put(MediaStore.MediaColumns.MIME_TYPE, type)
                        put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/Lumen")
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    },
                )
            }.getOrNull()
            val media = when {
                type.startsWith("video/") ->
                    insert(MediaStore.Video.Media.getContentUri(volume), Environment.DIRECTORY_MOVIES)
                type.startsWith("audio/") ->
                    insert(MediaStore.Audio.Media.getContentUri(volume), Environment.DIRECTORY_MUSIC)
                else -> null
            }
            val uri = media
                ?: insert(MediaStore.Downloads.getContentUri(volume), Environment.DIRECTORY_DOWNLOADS)
                ?: throw ShareException("Couldn't save $name")
            return IncomingFile(context, uri, type)
        }
    }
}

/** Half-received files, remembered by name, size and date so a later session can finish them. */
@RequiresApi(29)
internal class Partials(private val context: Context) {
    private val prefs = context.getSharedPreferences("lumen_share_partials", Context.MODE_PRIVATE)

    fun key(name: String, size: Long, modified: Long) = "$size|$modified|$name"

    fun find(key: String, name: String, mime: String): IncomingFile? {
        val saved = prefs.getString(key, null) ?: return null
        return IncomingFile.at(context, Uri.parse(saved.substringAfter('|')), name, mime)
    }

    fun remember(key: String, file: IncomingFile) {
        prefs.edit().putString(key, "${System.currentTimeMillis()}|${file.uri}").apply()
    }

    fun forget(key: String) {
        prefs.edit().remove(key).apply()
    }

    /** Android drops unfinished files after a week, so drop ours too. */
    fun prune() {
        val limit = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        prefs.all.forEach { (key, value) ->
            val saved = value as? String ?: return@forEach
            if ((saved.substringBefore('|').toLongOrNull() ?: 0L) < limit) {
                runCatching { context.contentResolver.delete(Uri.parse(saved.substringAfter('|')), null, null) }
                forget(key)
            }
        }
    }
}
