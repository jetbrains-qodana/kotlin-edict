package org.jetbrains.kotlin.incremental

import java.io.Closeable
import java.io.File

abstract class IncrementalKlibCompilerRunner<Args : CommonKlibBasedCompilerArguments> :
    IncrementalCompilerRunner<Args, IncrementalKlibCachesManager>() {
    override fun updateCaches(
        services: Services,
        caches: IncrementalKlibCachesManager,
        generatedFiles: List<GeneratedFile>,
        changesCollector: ChangesCollector,
    ) {
        val incrementalResults = services[IncrementalResultsConsumer::class.java] as IncrementalResultsConsumerImpl

        val klibCache = caches.platformCache

        klibCache.compareAndUpdate(incrementalResults, changesCollector)
        klibCache.clearCacheForRemovedClasses(changesCollector)
    }
}

abstract class IncrementalCompilerRunner<Args : CommonCompilerArguments, CacheManager : IncrementalCachesManager<*>> {
    protected abstract fun updateCaches(
        services: Services,
        caches: CacheManager,
        generatedFiles: List<GeneratedFile>,
        changesCollector: ChangesCollector,
    )
}

abstract class CommonCompilerArguments
abstract class CommonKlibBasedCompilerArguments : CommonCompilerArguments()

abstract class IncrementalCachesManager<PlatformCache : AbstractIncrementalCache<*>>(
    icContext: IncrementalCompilationContext,
    cachesRootDir: File,
) : Closeable {
    private val caches = arrayListOf<BasicMapsOwner>()

    @Synchronized
    protected fun <T : BasicMapsOwner> T.registerCache() {
        caches.add(this)
    }

    abstract val platformCache: PlatformCache

    @Synchronized
    override fun close() {
        caches.forEach { it.close() }
    }
}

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

class IncrementalKlibCache(
    cachesDir: File,
    icContext: IncrementalCompilationContext,
) : AbstractIncrementalCache<FqName>(cachesDir, icContext) {
    fun compareAndUpdate(incrementalResults: IncrementalResultsConsumerImpl, changesCollector: ChangesCollector) = Unit

    override fun clearCacheForRemovedClasses(changesCollector: ChangesCollector) = Unit
}

abstract class AbstractIncrementalCache<ClassName>(
    workingDir: File,
    protected val icContext: IncrementalCompilationContext,
) : BasicMapsOwner(workingDir), IncrementalCacheCommon

interface IncrementalCacheCommon {
    fun clearCacheForRemovedClasses(changesCollector: ChangesCollector)
}

open class BasicMapsOwner(val cachesDir: File) : Closeable {
    override fun close() = Unit
}

class FqName
class IncrementalCompilationContext
class ChangesCollector
open class GeneratedFile

interface IncrementalResultsConsumer
open class IncrementalResultsConsumerImpl : IncrementalResultsConsumer

class Services private constructor(private val map: Map<Class<*>, Any>) {
    @Suppress("UNCHECKED_CAST")
    operator fun <T> get(interfaceClass: Class<T>): T? = map[interfaceClass] as T?
}
