package org.jetbrains.kotlin.incremental

import java.io.Closeable
import java.io.File

enum class KlibCachePlatform {
    JS, Wasm, Native
}

class IncrementalKlibCachesManager(
    icContext: IncrementalCompilationContext,
    cachesRootDir: File,
    targetPlatform: KlibCachePlatform,
) : IncrementalCachesManager<IncrementalKlibCache>(icContext, cachesRootDir) {
    private val klibCacheFile = File(cachesRootDir, targetPlatform.name.lowercase()).apply { mkdirs() }
    override val platformCache = IncrementalKlibCache(klibCacheFile, icContext).apply { registerCache() }
}

abstract class IncrementalCachesManager<PlatformCache : AbstractIncrementalCache<*>>(
    icContext: IncrementalCompilationContext,
    cachesRootDir: File,
) : Closeable {
    private val caches = arrayListOf<BasicMapsOwner>()
    private var isClosed = false

    @Synchronized
    protected fun <T : BasicMapsOwner> T.registerCache() {
        check(!isClosed) { "This cache storage has already been closed" }
        caches.add(this)
    }

    abstract val platformCache: PlatformCache

    @Synchronized
    override fun close() {
        check(!isClosed) { "This cache storage has already been closed" }
        caches.forEach { it.close() }
        isClosed = true
    }
}

class IncrementalKlibCache(
    cachesDir: File,
    icContext: IncrementalCompilationContext,
) : AbstractIncrementalCache<FqName>(cachesDir, icContext)

abstract class AbstractIncrementalCache<ClassName>(
    workingDir: File,
    protected val icContext: IncrementalCompilationContext,
) : BasicMapsOwner(workingDir)

open class BasicMapsOwner(val cachesDir: File) : Closeable {
    override fun close() = Unit
}

class FqName
class IncrementalCompilationContext
