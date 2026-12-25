package com.example.data

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.AudioItem
import com.example.model.MediaFolder
import com.example.model.MediaItem
import com.example.model.MediaLibrarySnapshot
import com.example.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.util.Locale

data class MediaAccessCapability(
    val canReadVideos: Boolean,
    val canReadAudio: Boolean,
    val isPartialVisualAccess: Boolean,
)

class MediaStoreScanner(private val context: Context) {

    private val unknownArtistLabel = context.getString(R.string.unknown_artist)
    private val unknownAlbumLabel = context.getString(R.string.unknown_album)
    private val internalStorageLabel = context.getString(R.string.internal_storage)

    fun checkAccessCapability(): MediaAccessCapability {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val videoGranted = isGranted(Manifest.permission.READ_MEDIA_VIDEO)
            val audioGranted = isGranted(Manifest.permission.READ_MEDIA_AUDIO)
            val visualSelectedGranted = isGranted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            MediaAccessCapability(
                canReadVideos = videoGranted || visualSelectedGranted,
                canReadAudio = audioGranted,
                isPartialVisualAccess = !videoGranted && visualSelectedGranted,
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val videoGranted = isGranted(Manifest.permission.READ_MEDIA_VIDEO)
            val audioGranted = isGranted(Manifest.permission.READ_MEDIA_AUDIO)
            MediaAccessCapability(
                canReadVideos = videoGranted,
                canReadAudio = audioGranted,
                isPartialVisualAccess = false,
            )
        } else {
            val legacyGranted = isGranted(Manifest.permission.READ_EXTERNAL_STORAGE)
            MediaAccessCapability(
                canReadVideos = legacyGranted,
                canReadAudio = legacyGranted,
                isPartialVisualAccess = false,
            )
        }
    }

    private fun isGranted(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    suspend fun scanLibrary(capability: MediaAccessCapability): MediaLibrarySnapshot =
        withContext(Dispatchers.IO) {
            coroutineScope {
                val videosDeferred = async {
                    if (capability.canReadVideos) queryVideos(context.contentResolver) else emptyList()
                }
                val audiosDeferred = async {
                    if (capability.canReadAudio) queryAudio(context.contentResolver) else emptyList()
                }

                val hidden = Companions.hidden(context)
                val videos = videosDeferred.await().filter { it.bucketId.toString() !in hidden }
                    .map { repairIfNeeded(it) }
                val audios = audiosDeferred.await().filter { it.bucketId.toString() !in hidden }
                val folders = buildFolders(videos, audios)

                MediaLibrarySnapshot(
                    videos = videos,
                    audios = audios,
                    folders = folders,
                )
            }
        }

    /** Reads the file itself when Android's index has no length or size for it. */
    private fun repairIfNeeded(video: VideoItem): VideoItem {
        if (video.durationMs > 0L && video.width > 0 && video.height > 0) return video
        return runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, video.contentUri)
                fun read(key: Int): Long = retriever.extractMetadata(key)?.toLongOrNull() ?: 0L
                val duration = read(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    .takeIf { it > 0L } ?: video.durationMs
                val width = read(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt()
                    .takeIf { it > 0 } ?: video.width
                val height = read(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
                    .takeIf { it > 0 } ?: video.height
                video.copy(
                    durationMs = duration,
                    width = width,
                    height = height,
                    formattedDuration = formatDuration(duration),
                    formattedResolution = formatResolution(width, height),
                )
            } finally {
                retriever.release()
            }
        }.getOrDefault(video)
    }

    private fun queryVideos(resolver: ContentResolver): List<VideoItem> {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.TITLE)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.DATE_MODIFIED)
            add(MediaStore.Video.Media.MIME_TYPE)
            add(MediaStore.Video.Media.BUCKET_ID)
            add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val items = ArrayList<VideoItem>(256)
        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC"

        runCatching {
            resolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)
                val bucketNameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    val duration = cursor.getLong(durationCol).coerceAtLeast(0L)
                    if (size <= 0L && duration <= 0L) continue

                    val displayName = cursor.getString(displayNameCol).orEmpty()
                    val rawTitle = cursor.getString(titleCol).orEmpty()
                    val title = displayName.substringBeforeLast('.').ifBlank { rawTitle }.ifBlank { "Video $id" }
                    val dateModified = cursor.getLong(dateCol).coerceAtLeast(0L)
                    val mimeType = cursor.getString(mimeCol).orEmpty().ifBlank { "video/*" }
                    val bucketId = cursor.getLong(bucketIdCol)
                    val bucketName = cursor.getString(bucketNameCol).orEmpty().ifBlank { internalStorageLabel }
                    val relativePath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty() else ""
                    val width = cursor.getInt(widthCol).coerceAtLeast(0)
                    val height = cursor.getInt(heightCol).coerceAtLeast(0)

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id,
                    )

                    items.add(
                        VideoItem(
                            id = id,
                            contentUri = contentUri,
                            title = title,
                            displayName = displayName,
                            durationMs = duration,
                            sizeBytes = size,
                            dateModifiedSec = dateModified,
                            mimeType = mimeType,
                            bucketId = bucketId,
                            bucketName = bucketName,
                            relativePath = relativePath.trimEnd('/'),
                            formattedDuration = formatDuration(duration),
                            formattedSize = formatFileSize(size),
                            thumbnailCacheKey = "lumen_v2_${id}_${dateModified}",
                            width = width,
                            height = height,
                            formattedResolution = formatResolution(width, height),
                        ),
                    )
                }
            }
        }
        return items
    }

    private fun queryAudio(resolver: ContentResolver): List<AudioItem> {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.DATE_MODIFIED)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.BUCKET_ID)
                add(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} >= 10000"
        val sortOrder = "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"
        val items = ArrayList<AudioItem>(256)
        val albumArtBaseUri = UriCache.ALBUM_ART_URI

        runCatching {
            resolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val bucketIdCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.BUCKET_ID)
                } else {
                    -1
                }
                val bucketNameCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
                } else {
                    -1
                }
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    val duration = cursor.getLong(durationCol).coerceAtLeast(0L)
                    if (size <= 0L && duration <= 0L) continue

                    val displayName = cursor.getString(displayNameCol).orEmpty()
                    val rawTitle = cursor.getString(titleCol).orEmpty()
                    val title = rawTitle.ifBlank { displayName.substringBeforeLast('.') }.ifBlank { "Track $id" }
                    val dateModified = cursor.getLong(dateCol).coerceAtLeast(0L)
                    val mimeType = cursor.getString(mimeCol).orEmpty().ifBlank { "audio/*" }

                    val rawArtist = cursor.getString(artistCol).orEmpty()
                    val artist = if (rawArtist.isBlank() || rawArtist == "<unknown>") {
                        unknownArtistLabel
                    } else {
                        rawArtist
                    }

                    val rawAlbum = cursor.getString(albumCol).orEmpty()
                    val album = if (rawAlbum.isBlank() || rawAlbum == "<unknown>") {
                        unknownAlbumLabel
                    } else {
                        rawAlbum
                    }

                    val albumId = cursor.getLong(albumIdCol).coerceAtLeast(0L)
                    val relativePath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty().trimEnd('/') else ""
                    val rawBucketName = if (bucketNameCol >= 0) cursor.getString(bucketNameCol).orEmpty() else ""
                    val bucketName = rawBucketName.ifBlank {
                        relativePath.substringAfterLast('/').ifBlank { album }
                    }.ifBlank { internalStorageLabel }

                    val bucketId = if (bucketIdCol >= 0) {
                        cursor.getLong(bucketIdCol)
                    } else {
                        bucketName.hashCode().toLong()
                    }

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id,
                    )
                    val albumArtUri = ContentUris.withAppendedId(albumArtBaseUri, albumId)

                    items.add(
                        AudioItem(
                            id = id,
                            contentUri = contentUri,
                            title = title,
                            displayName = displayName,
                            durationMs = duration,
                            sizeBytes = size,
                            dateModifiedSec = dateModified,
                            mimeType = mimeType,
                            bucketId = bucketId,
                            bucketName = bucketName,
                            relativePath = relativePath,
                            formattedDuration = formatDuration(duration),
                            formattedSize = formatFileSize(size),
                            thumbnailCacheKey = "lumen_a_${albumId}_${id}_${dateModified}",
                            artist = artist,
                            album = album,
                            albumId = albumId,
                            albumArtUri = albumArtUri,
                        ),
                    )
                }
            }
        }
        return items
    }

    private fun buildFolders(
        videos: List<VideoItem>,
        audios: List<AudioItem>,
    ): List<MediaFolder> {
        val grouped = LinkedHashMap<Long, MutableList<MediaItem>>()
        for (video in videos) {
            grouped.getOrPut(video.bucketId) { ArrayList() }.add(video)
        }
        for (audio in audios) {
            grouped.getOrPut(audio.bucketId) { ArrayList() }.add(audio)
        }

        return grouped.entries.map { (bucketId, list) ->
            var videoCount = 0
            var audioCount = 0
            var totalSize = 0L
            var latestModified = 0L
            var folderName = internalStorageLabel
            var relPath = ""

            for (item in list) {
                if (item is VideoItem) videoCount++ else audioCount++
                totalSize += item.sizeBytes
                if (item.dateModifiedSec > latestModified) {
                    latestModified = item.dateModifiedSec
                }
                if (folderName == internalStorageLabel && item.bucketName.isNotBlank()) {
                    folderName = item.bucketName
                }
                if (relPath.isEmpty() && item.relativePath.isNotEmpty()) {
                    relPath = item.relativePath
                }
            }

            // Pick up to 4 representative thumbnails, prioritizing video thumbnails & distinct album IDs
            val previews = ArrayList<MediaItem>(4)
            val seenAlbumIds = HashSet<Long>()
            for (item in list) {
                if (previews.size >= 4) break
                when (item) {
                    is VideoItem -> previews.add(item)
                    is AudioItem -> {
                        if (seenAlbumIds.add(item.albumId)) {
                            previews.add(item)
                        }
                    }
                }
            }

            MediaFolder(
                bucketId = bucketId,
                name = folderName,
                relativePath = relPath,
                videoCount = videoCount,
                audioCount = audioCount,
                totalSizeBytes = totalSize,
                latestDateModifiedSec = latestModified,
                formattedTotalSize = formatFileSize(totalSize),
                previewItems = previews,
                items = list,
            )
        }.sortedByDescending { it.latestDateModifiedSec }
    }

    private object UriCache {
        val ALBUM_ART_URI = android.net.Uri.parse("content://media/external/audio/albumart")
    }

    companion object {
        fun formatDuration(durationMs: Long): String {
            if (durationMs <= 0L) return "0:00"
            val totalSeconds = durationMs / 1000L
            val seconds = totalSeconds % 60L
            val minutes = (totalSeconds / 60L) % 60L
            val hours = totalSeconds / 3600L
            return if (hours > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%d:%02d", minutes, seconds)
            }
        }

        fun formatFileSize(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            val kb = 1024.0
            val mb = kb * 1024.0
            val gb = mb * 1024.0
            return when {
                bytes >= gb -> String.format(Locale.US, "%.1f GB", bytes / gb)
                bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
                bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
                else -> "$bytes B"
            }
        }

        fun formatResolution(width: Int, height: Int): String {
            if (width <= 0 || height <= 0) return ""
            val shortEdge = minOf(width, height)
            // Widescreen films are cropped in height, so the long edge counts too.
            val longEdge = maxOf(width, height)
            return when {
                shortEdge >= 2160 || longEdge >= 3800 -> "4K"
                shortEdge >= 1440 || longEdge >= 2500 -> "1440p"
                shortEdge >= 1080 || longEdge >= 1900 -> "1080p"
                shortEdge >= 720 || longEdge >= 1260 -> "720p"
                shortEdge >= 480 || longEdge >= 840 -> "480p"
                else -> "${width}×${height}"
            }
        }
    }
}
