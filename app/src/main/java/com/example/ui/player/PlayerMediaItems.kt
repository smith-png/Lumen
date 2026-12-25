package com.example.ui.player

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.media3.common.C
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.MediaMetadata
import com.example.model.AudioItem
import com.example.model.MediaItem
import com.example.model.VideoItem

data class ExternalSubtitleConfig(
    val uri: Uri,
    val label: String,
    val mimeType: String,
)

fun buildExoMediaItem(
    item: MediaItem,
    externalSubtitle: ExternalSubtitleConfig? = null,
): ExoMediaItem {
    val metadataBuilder = MediaMetadata.Builder()
        .setTitle(item.title)

    when (item) {
        is AudioItem -> {
            metadataBuilder
                .setArtist(item.artist)
                .setAlbumTitle(item.album)
            if (item.albumId > 0L) {
                val artworkUri = ContentUris.withAppendedId(
                    Uri.parse("content://media/external/audio/albumart"),
                    item.albumId,
                )
                metadataBuilder.setArtworkUri(artworkUri)
            }
        }
        is VideoItem -> {
            metadataBuilder.setSubtitle(item.bucketName)
            metadataBuilder.setMediaType(MediaMetadata.MEDIA_TYPE_VIDEO)
        }
    }

    val builder = ExoMediaItem.Builder()
        .setMediaId(item.id.toString())
        .setUri(item.contentUri)
        .setMediaMetadata(metadataBuilder.build())

    if (externalSubtitle != null) {
        val subtitleConfig = ExoMediaItem.SubtitleConfiguration.Builder(externalSubtitle.uri)
            .setMimeType(externalSubtitle.mimeType)
            .setLabel(externalSubtitle.label)
            .setLanguage("und")
            .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
            .build()
        builder.setSubtitleConfigurations(listOf(subtitleConfig))
    }
    return builder.build()
}

internal fun resolveDisplayName(context: Context, uri: Uri): String? {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx)
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')
}
