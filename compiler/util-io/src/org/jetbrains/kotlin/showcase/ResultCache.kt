/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.showcase.cache

/**
 * Marks result cache operations whose behaviour may still change between releases.
 */
@RequiresOptIn(message = "This result cache operation is experimental.", level = RequiresOptIn.Level.WARNING)
@Retention(AnnotationRetention.BINARY)
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.CLASS)
annotation class ExperimentalResultCacheApi

/**
 * Source of the current time for cache expiry, in milliseconds since an arbitrary fixed point.
 */
fun interface CacheClock {
    fun nowMillis(): Long
}

/**
 * Analysis results stored by key, each kept for a limited time after it was put.
 */
interface ResultCache<K : Any, V : Any> {
    /** The number of stored entries, including expired ones that were not compacted yet. */
    val size: Int

    /** The value stored for [key], or `null` when there is none or it has expired. */
    operator fun get(key: K): V?

    fun put(key: K, value: V)

    fun invalidate(key: K)

    /**
     * Removes expired entries now instead of on the next access to each of them.
     */
    @ExperimentalResultCacheApi
    fun compact()
}

/**
 * A value together with the time it was stored at, as given by a [CacheClock].
 */
class CacheEntry<V : Any>(val value: V, val storedAtMillis: Long)

class InMemoryResultCacheImpl<K : Any, V : Any>(
    private val entries: MutableMap<K, CacheEntry<V>>,
    private val clock: CacheClock,
    private val timeToLiveMillis: Long,
) : ResultCache<K, V> {
    override val size: Int
        get() = entries.size

    override fun get(key: K): V? {
        val entry = entries[key] ?: return null
        if (isExpired(entry)) {
            entries.remove(key)
            return null
        }
        return entry.value
    }

    override fun put(key: K, value: V) {
        entries[key] = CacheEntry(value, clock.nowMillis())
    }

    override fun invalidate(key: K) {
        entries.remove(key)
    }

    @ExperimentalResultCacheApi
    override fun compact() {
        // TODO: also evict by total size once entries report their weight
        val iterator = entries.values.iterator()
        while (iterator.hasNext()) {
            if (isExpired(iterator.next())) iterator.remove()
        }
    }

    private fun isExpired(entry: CacheEntry<V>): Boolean = clock.nowMillis() - entry.storedAtMillis > timeToLiveMillis
}

/**
 * Counts how often caches were released and how many entries they held at that point.
 */
class CacheStatistics {
    var releases: Int = 0
        private set

    var releasedEntries: Int = 0
        private set

    fun recordRelease(entryCount: Int) {
        releases += 1
        releasedEntries += entryCount
    }
}

/**
 * Releases the result caches of a build once its analysis has finished.
 */
class CacheMaintenance(private val statistics: CacheStatistics) {
    @OptIn(ExperimentalResultCacheApi::class)
    fun releaseAfterBuild(cache: ResultCache<*, *>) {
        statistics.recordRelease(cache.size)
        cache.compact()
    }
}
