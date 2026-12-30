package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.MediaThumbnailFetcher
import com.example.data.MediaThumbnailKeyer
import com.example.data.PlayerPrefs
import com.example.ui.theme.AccentStore

class LumenApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        com.example.monitor.ResourceMonitor.attach(this)
        AccentStore.load(this)
        com.example.wellbeing.Wellbeing.start(this)
        PlayerPrefs.load(this)
        com.example.timer.TimerPrefs.load(this)
        com.example.timer.Presets.load(this)
        com.example.timer.TimerBubbleService.watch(this)
        com.example.update.Updater.cleanUp(this)
    }

    private var cachedDiskCache: DiskCache? = null

    override fun newImageLoader(): ImageLoader {
        val diskCache = DiskCache.Builder()
            .directory(cacheDir.resolve("lumen_thumb_cache"))
            .maxSizeBytes(160L * 1024L * 1024L)
            .build()
            .also { cachedDiskCache = it }

        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.22)
                    .build()
            }
            .diskCache { diskCache }
            .components {
                add(MediaThumbnailKeyer())
                add(MediaThumbnailFetcher.Factory { cachedDiskCache })
            }
            .crossfade(160)
            .respectCacheHeaders(false)
            .build()
    }
}
