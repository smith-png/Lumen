package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.CancellationSignal
import android.provider.MediaStore
import android.util.Size
import coil.ImageLoader
import coil.decode.DataSource
import coil.disk.DiskCache
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.key.Keyer
import coil.request.Options
import coil.size.pxOrElse
import com.example.model.AudioItem
import com.example.model.MediaItem
import com.example.model.VideoItem
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

data class MediaThumbnailRequest(
    val item: MediaItem,
    val targetWidthPx: Int = 420,
    val targetHeightPx: Int = 420,
)

class MediaThumbnailKeyer : Keyer<MediaThumbnailRequest> {
    override fun key(data: MediaThumbnailRequest, options: Options): String {
        return "${data.item.thumbnailCacheKey}_${data.targetWidthPx}x${data.targetHeightPx}"
    }
}

class MediaThumbnailFetcher(
    private val data: MediaThumbnailRequest,
    private val options: Options,
    private val diskCache: DiskCache?,
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val context = options.context
        val cacheKey = "${data.item.thumbnailCacheKey}_${data.targetWidthPx}x${data.targetHeightPx}"

        // 1. Fast hit from persistent JPEG disk cache
        diskCache?.openSnapshot(cacheKey)?.use { snapshot ->
            val file = snapshot.data.toFile()
            val cachedBitmap = BitmapFactory.decodeFile(file.absolutePath)
            if (cachedBitmap != null) {
                return DrawableResult(
                    drawable = BitmapDrawable(context.resources, cachedBitmap),
                    isSampled = true,
                    dataSource = DataSource.DISK,
                )
            }
        }

        // 2. Decode on-demand from MediaStore / MediaMetadataRetriever
        val width = options.size.width.pxOrElse { data.targetWidthPx }.coerceIn(96, 640)
        val height = options.size.height.pxOrElse { data.targetHeightPx }.coerceIn(96, 640)

        val bitmap = when (val item = data.item) {
            is VideoItem -> loadVideoThumbnail(context, item, width, height)
            is AudioItem -> loadAudioArtwork(context, item, width, height)
        } ?: return null

        // 3. Persist compressed JPEG thumbnail to Coil's DiskCache for subsequent runs/scrolls
        writeBitmapToDiskCache(cacheKey, bitmap)

        return DrawableResult(
            drawable = BitmapDrawable(context.resources, bitmap),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    private suspend fun loadVideoThumbnail(
        context: Context,
        item: VideoItem,
        width: Int,
        height: Int,
    ): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val loaded = loadThumbnailApi29(context, item.contentUri, width, height)
            if (loaded != null) return loaded
        }

        @Suppress("DEPRECATION")
        val legacyThumb = runCatching {
            MediaStore.Video.Thumbnails.getThumbnail(
                context.contentResolver,
                item.id,
                MediaStore.Video.Thumbnails.MINI_KIND,
                null,
            )
        }.getOrNull()
        if (legacyThumb != null) return legacyThumb

        return runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, item.contentUri)
                retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.frameAtTime
            } finally {
                retriever.release()
            }
        }.getOrNull()
    }

    private suspend fun loadAudioArtwork(
        context: Context,
        item: AudioItem,
        width: Int,
        height: Int,
    ): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val loaded = loadThumbnailApi29(context, item.contentUri, width, height)
            if (loaded != null) return loaded
        }

        val albumArtStream = runCatching {
            context.contentResolver.openInputStream(item.albumArtUri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }.getOrNull()
        if (albumArtStream != null) return albumArtStream

        return runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, item.contentUri)
                val artBytes = retriever.embeddedPicture
                if (artBytes != null) {
                    BitmapFactory.decodeByteArray(artBytes, 0, artBytes.size)
                } else {
                    null
                }
            } finally {
                retriever.release()
            }
        }.getOrNull()
    }

    private suspend fun loadThumbnailApi29(
        context: Context,
        uri: android.net.Uri,
        width: Int,
        height: Int,
    ): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return suspendCancellableCoroutine { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            val result = runCatching {
                context.contentResolver.loadThumbnail(uri, Size(width, height), signal)
            }.getOrNull()
            if (cont.isActive) {
                cont.resume(result)
            }
        }
    }

    private fun writeBitmapToDiskCache(cacheKey: String, bitmap: Bitmap) {
        val cache = diskCache ?: return
        runCatching {
            val editor = cache.openEditor(cacheKey) ?: return
            var committed = false
            try {
                val out = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
                editor.data.toFile().writeBytes(out.toByteArray())
                editor.commit()
                committed = true
            } finally {
                if (!committed) {
                    editor.abort()
                }
            }
        }
    }

    class Factory(
        private val diskCacheProvider: () -> DiskCache?,
    ) : Fetcher.Factory<MediaThumbnailRequest> {
        override fun create(
            data: MediaThumbnailRequest,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher {
            return MediaThumbnailFetcher(
                data = data,
                options = options,
                diskCache = diskCacheProvider(),
            )
        }
    }
}
