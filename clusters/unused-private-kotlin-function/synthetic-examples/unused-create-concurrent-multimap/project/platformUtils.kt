package org.jetbrains.kotlin.utils

import com.intellij.util.containers.MultiMap

fun <K, V> createConcurrentMultiMap(): MultiMap<K, V> =
    MultiMap.createConcurrent<K, V>()
