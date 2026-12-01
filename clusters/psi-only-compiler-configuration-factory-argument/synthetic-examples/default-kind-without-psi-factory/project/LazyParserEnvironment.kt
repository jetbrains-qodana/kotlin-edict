package org.jetbrains.kotlin.kmp.infra

import com.intellij.openapi.Disposable
import org.jetbrains.kotlin.CoreEnvironmentDeprecation
import org.jetbrains.kotlin.cli.create
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.config.CompilerConfiguration

class LazyParserEnvironment(disposable: Disposable) {
    init {
        @OptIn(CoreEnvironmentDeprecation::class)
        KotlinCoreEnvironment.create(disposable, CompilerConfiguration.create())
    }
}
