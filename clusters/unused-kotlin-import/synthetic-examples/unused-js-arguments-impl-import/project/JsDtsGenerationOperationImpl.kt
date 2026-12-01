@file:Suppress("EnumValuesSoftDeprecate")

package org.jetbrains.kotlin.buildtools.internal.js.operations

import org.jetbrains.kotlin.buildtools.internal.arguments.JsArgumentsImpl
import java.nio.file.Path

internal class JsDtsGenerationOperationImpl private constructor(
    val klibs: List<Path>,
    val outputDirectory: Path,
)
