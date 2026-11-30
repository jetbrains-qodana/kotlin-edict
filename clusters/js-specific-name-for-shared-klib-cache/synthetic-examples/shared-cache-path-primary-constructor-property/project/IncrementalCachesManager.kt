package org.jetbrains.kotlin.incremental

import java.io.File

class IncrementalKlibCachesManager(private val jsCacheDir: File) {
    val platformCache = IncrementalKlibCache(jsCacheDir)
}

class IncrementalKlibCache(val cacheDir: File)
