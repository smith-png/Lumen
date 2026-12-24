package com.example.model

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
sealed interface MediaItem {
    val id: Long
    val contentUri: Uri
    val title: String
    val displayName: String
    val durationMs: Long
    val sizeBytes: Long
    val dateModifiedSec: Long
    val mimeType: String
    val bucketId: Long
    val bucketName: String
    val relativePath: String
    val formattedDuration: String
    val formattedSize: String
    val thumbnailCacheKey: String
}

@Immutable
data class VideoItem(
    override val id: Long,
    override val contentUri: Uri,
    override val title: String,
    override val displayName: String,
    override val durationMs: Long,
    override val sizeBytes: Long,
    override val dateModifiedSec: Long,
    override val mimeType: String,
    override val bucketId: Long,
    override val bucketName: String,
    override val relativePath: String,
    override val formattedDuration: String,
    override val formattedSize: String,
    override val thumbnailCacheKey: String,
    val width: Int,
    val height: Int,
    val formattedResolution: String,
) : MediaItem

@Immutable
data class AudioItem(
    override val id: Long,
    override val contentUri: Uri,
    override val title: String,
    override val displayName: String,
    override val durationMs: Long,
    override val sizeBytes: Long,
    override val dateModifiedSec: Long,
    override val mimeType: String,
    override val bucketId: Long,
    override val bucketName: String,
    override val relativePath: String,
    override val formattedDuration: String,
    override val formattedSize: String,
    override val thumbnailCacheKey: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val albumArtUri: Uri,
) : MediaItem

@Immutable
data class MediaFolder(
    val bucketId: Long,
    val name: String,
    val relativePath: String,
    val videoCount: Int,
    val audioCount: Int,
    val totalSizeBytes: Long,
    val latestDateModifiedSec: Long,
    val formattedTotalSize: String,
    val previewItems: List<MediaItem>,
    val items: List<MediaItem>,
) {
    val totalItemCount: Int get() = videoCount + audioCount
}

enum class LibraryTab {
    VIDEOS,
    MUSIC,
    FOLDERS,
    PLAYLISTS,
}

enum class SortField {
    DATE_MODIFIED,
    NAME,
    DURATION,
    SIZE,
}

enum class SortOrder {
    DESCENDING,
    ASCENDING,
}

enum class PermissionStatus {
    CHECKING,
    GRANTED,
    PARTIAL,
    DENIED_CAN_ASK,
    DENIED_PERMANENTLY,
}

@Immutable
data class MediaLibrarySnapshot(
    val videos: List<VideoItem> = emptyList(),
    val audios: List<AudioItem> = emptyList(),
    val folders: List<MediaFolder> = emptyList(),
)
