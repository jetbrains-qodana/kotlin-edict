package org.jetbrains.kotlin.incremental

abstract class IncrementalCachesManager<out PlatformCache> {
    abstract val platformCache: PlatformCache
}

class IncrementalKlibCache {
    fun clear() = Unit
}

class IncrementalKlibCompilerRunner {
    fun clearCache(caches: IncrementalCachesManager<IncrementalKlibCache>) {
        val jsCache = caches.platformCache
        jsCache.clear()
    }
}
