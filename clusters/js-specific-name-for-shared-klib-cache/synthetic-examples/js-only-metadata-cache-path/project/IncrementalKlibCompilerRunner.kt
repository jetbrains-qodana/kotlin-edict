package org.jetbrains.kotlin.incremental

import java.io.File

class IncrementalKlibCompilerRunner {
    fun openJsMetadataCache(outputDir: File): JsMetadataCache {
        val jsCacheDir = File(outputDir, "js-metadata")
        return JsMetadataCache(jsCacheDir)
    }
}

class JsMetadataCache(val cacheDir: File)
