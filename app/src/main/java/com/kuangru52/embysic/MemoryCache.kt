package com.kuangru52.embysic

import java.util.concurrent.ConcurrentHashMap

/**
 * Process-local caches shared by screens. ConcurrentHashMap protects folder-cache
 * updates that may be triggered by asynchronous fragment requests.
 */
object MemoryCache {
    @Volatile
    var recentItems: List<EmbyItem>? = null

    @Volatile
    var favoriteItems: List<EmbyItem>? = null

    val libraryFoldersCache: MutableMap<String, List<EmbyItem>> = ConcurrentHashMap()
}
