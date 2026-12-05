package com.kuangru52.embysic

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

@UnstableApi
object CacheManager {
    @Volatile
    private var cache: SimpleCache? = null

    /**
     * SimpleCache must be process-wide and must not be constructed twice for the
     * same directory. Synchronization protects concurrent service initialization.
     */
    @Synchronized
    fun getCache(context: Context): SimpleCache {
        cache?.let { return it }

        val appContext = context.applicationContext
        val cacheRoot = appContext.getExternalFilesDir(null) ?: appContext.cacheDir
        val cacheDir = File(cacheRoot, "music_cache")
        if (!cacheDir.exists() && !cacheDir.mkdirs()) {
            throw IllegalStateException("Unable to create music cache directory")
        }

        val evictor = LeastRecentlyUsedCacheEvictor(1024L * 1024L * 1024L)
        val databaseProvider = StandaloneDatabaseProvider(appContext)
        return SimpleCache(cacheDir, evictor, databaseProvider).also { cache = it }
    }
}
