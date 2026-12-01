package org.jetbrains.kotlin.kmp.infra

import com.intellij.openapi.Disposable
import org.jetbrains.kotlin.CoreEnvironmentDeprecation
import org.jetbrains.kotlin.cli.create
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.psi.KtPsiFactory

@OptIn(CoreEnvironmentDeprecation::class)
fun createParserFactory(disposable: Disposable): KtPsiFactory {
    val environment = KotlinCoreEnvironment.create(disposable, CompilerConfiguration.create())
    return KtPsiFactory(environment.project)
}
