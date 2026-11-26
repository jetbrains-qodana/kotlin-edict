@file:UseSerializers(PathAsStringSerializer::class)

package org.jetbrains.kotlin.buildtools.internal.arguments

import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import org.jetbrains.kotlin.buildtools.api.arguments.CompilerPluginOption
import org.jetbrains.kotlin.buildtools.internal.serializability.PathAsStringSerializer

@Serializable
internal data class CompilerPluginOptionImpl(val key: String, val value: String) {
    internal fun toApi(): CompilerPluginOption = CompilerPluginOption(key, value)
}

internal fun CompilerPluginOption.toImpl(): CompilerPluginOptionImpl = CompilerPluginOptionImpl(key, value)
