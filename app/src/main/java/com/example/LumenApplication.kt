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
        clearNavigationBars()
        com.example.monitor.ResourceMonitor.attach(this)
        AccentStore.load(this)
        com.example.wellbeing.Wellbeing.start(this)
        PlayerPrefs.load(this)
        com.example.together.Together.load(this)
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

    /** Every screen draws behind the gesture bar, with no system colour or scrim over it. */
    private fun clearNavigationBars() {
        registerActivityLifecycleCallbacks(object : android.app.Application.ActivityLifecycleCallbacks {
            @Suppress("DEPRECATION")
            override fun onActivityResumed(activity: android.app.Activity) {
                val window = activity.window
                androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
            }
            override fun onActivityCreated(a: android.app.Activity, b: android.os.Bundle?) = Unit
            override fun onActivityStarted(a: android.app.Activity) = Unit
            override fun onActivityPaused(a: android.app.Activity) = Unit
            override fun onActivityStopped(a: android.app.Activity) = Unit
            override fun onActivitySaveInstanceState(a: android.app.Activity, b: android.os.Bundle) = Unit
            override fun onActivityDestroyed(a: android.app.Activity) = Unit
        })
    }
}
