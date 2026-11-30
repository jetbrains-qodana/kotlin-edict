package org.jetbrains.kotlin.incremental

import java.io.File

class IncrementalKlibCachesManager(cacheDir: File) {
    private val registeredCaches = mutableListOf<IncrementalKlibCache>()
    val jsCache = IncrementalKlibCache(cacheDir).apply { registerCache() }

    private fun IncrementalKlibCache.registerCache() {
        registeredCaches.add(this)
    }
}

class IncrementalKlibCache(val cacheDir: File)
