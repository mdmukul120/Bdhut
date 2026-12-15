package com.example

import android.app.Application
import android.graphics.Bitmap
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import com.example.data.network.HttpClientProvider
import com.example.security.CricPlayIntegrityGuard
import okhttp3.Dispatcher
import java.io.File

class CricPlayApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        CricPlayIntegrityGuard.init(this)
    }

    override fun newImageLoader(): ImageLoader {
        val allowHardwareBitmaps = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        val bitmapConfig = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Bitmap.Config.RGB_565
        } else {
            Bitmap.Config.ARGB_8888
        }
        val imageHttpClient = HttpClientProvider.client.newBuilder()
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 64
                    maxRequestsPerHost = 12
                }
            )
            .build()

        return ImageLoader.Builder(this)
            .okHttpClient { imageHttpClient }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.30)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "cricplay_image_cache"))
                    .maxSizeBytes(96L * 1024L * 1024L)
                    .build()
            }
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .allowHardware(allowHardwareBitmaps)
            .bitmapConfig(bitmapConfig)
            .crossfade(120)
            .respectCacheHeaders(false)
            .build()
    }
}
