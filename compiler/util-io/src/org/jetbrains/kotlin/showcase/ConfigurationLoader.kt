/*
 * Copyright 2010-2026 JetBrains s.r.o. and Kotlin Programming Language contributors.
 * Use of this source code is governed by the Apache 2.0 license that can be found in the license/LICENSE.txt file.
 */

package org.jetbrains.kotlin.showcase.config

import kotlin.reflect.*
import kotlin.reflect.KClass

/**
 * A setting read from a properties file: its key, the type its value is parsed to, and the configuration property
 * that receives the parsed value.
 */
class SettingBinding<C : Any, T : Any>(
    val key: String,
    val type: KClass<T>,
    val property: KMutableProperty1<C, T?>,
)

/**
 * Parses raw property values to the types of their bindings.
 */
interface ValueParser {
    /** The value of [raw] as an instance of [type], or `null` when [raw] is not a valid value of that type. */
    fun <T : Any> parse(raw: String, type: KClass<T>): T?
}

/**
 * Fills a configuration object from raw properties and reports the keys whose values could not be parsed.
 */
class ConfigurationLoader<C : Any>(
    private val bindings: List<SettingBinding<C, *>>,
    private val parser: ValueParser,
) {
    /**
     * Writes the bound properties of [target] that [properties] has values for, and leaves the others unchanged.
     *
     * @return the keys whose values could not be parsed, in the order of the bindings.
     */
    fun load(target: C, properties: Map<String, String>): List<String> {
        val rejectedKeys = mutableListOf<String>()
        for (binding in bindings) {
            val raw = properties[binding.key] ?: continue
            if (!bind(target, binding, raw)) rejectedKeys += binding.key
        }
        return rejectedKeys
    }

    private fun <T : Any> bind(target: C, binding: SettingBinding<C, T>, raw: String): Boolean {
        val value = parser.parse(raw, binding.type) ?: return false
        binding.property.set(target, value)
        return true
    }
}
