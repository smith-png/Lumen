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

data class SharedFile(val uri: Uri, val name: String, val size: Long, val mime: String)

/** Name, size and type of a picked file, or null if its size can't be known. */
internal fun describe(context: Context, uri: Uri): SharedFile? = runCatching {
    var name: String? = null
    var size = -1L
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
        ?.use {
            if (it.moveToFirst()) {
                name = it.getString(0)
                if (!it.isNull(1)) size = it.getLong(1)
            }
        }
    if (size < 0) size = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
    if (size < 0) return null
    val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
    SharedFile(uri, safeName(name ?: "file"), size, mime)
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
internal class IncomingFile(private val context: Context, name: String, mime: String) {
    val mime: String = MimeTypeMap.getSingleton()
        .getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: mime
    val uri: Uri

    init {
        val volume = MediaStore.VOLUME_EXTERNAL_PRIMARY
        fun insert(collection: Uri, folder: String, type: String): Uri? = runCatching {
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
            this.mime.startsWith("video/") ->
                insert(MediaStore.Video.Media.getContentUri(volume), Environment.DIRECTORY_MOVIES, this.mime)
            this.mime.startsWith("audio/") ->
                insert(MediaStore.Audio.Media.getContentUri(volume), Environment.DIRECTORY_MUSIC, this.mime)
            else -> null
        }
        uri = media
            ?: insert(MediaStore.Downloads.getContentUri(volume), Environment.DIRECTORY_DOWNLOADS, this.mime)
            ?: throw ShareException("Couldn't save $name")
    }

    fun open() = context.contentResolver.openOutputStream(uri, "w") ?: throw ShareException("Couldn't save the file")

    fun publish() {
        context.contentResolver.update(
            uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null,
        )
    }

    fun discard() {
        runCatching { context.contentResolver.delete(uri, null, null) }
    }
}
