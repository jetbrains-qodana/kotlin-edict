package org.jetbrains.kotlin.kmp.infra

import org.jetbrains.kotlin.cli.create
import org.jetbrains.kotlin.cli.parseTreeKind
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.syntax.PsiParseTreeKind

fun createPsiConfiguration(): CompilerConfiguration = CompilerConfiguration.create().apply {
    this@apply.parseTreeKind = PsiParseTreeKind
}
