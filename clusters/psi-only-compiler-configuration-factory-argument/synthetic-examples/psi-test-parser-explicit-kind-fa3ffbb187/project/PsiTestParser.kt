package org.jetbrains.kotlin.kmp.infra

import com.intellij.openapi.Disposable
import com.intellij.psi.PsiElement
import com.intellij.psi.util.elementType
import org.jetbrains.kotlin.CoreEnvironmentDeprecation
import org.jetbrains.kotlin.cli.create
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.psi.KtPsiFactory
import org.jetbrains.kotlin.psi.psiUtil.startOffset
import org.jetbrains.kotlin.syntax.PsiParseTreeKind

class PsiTestParser(disposable: Disposable) : AbstractTestParser<PsiElement>(ParseMode.Full) {
    @OptIn(CoreEnvironmentDeprecation::class)
    private val environment: KotlinCoreEnvironment =
        KotlinCoreEnvironment.create(disposable, CompilerConfiguration.create(parseTreeKind = PsiParseTreeKind))
    private val ktPsiFactory = KtPsiFactory(environment.project)

    override fun parse(fileName: String, text: String): TestParseNode<out PsiElement> {
        return ktPsiFactory.createFile(fileName, text).toTestParseTree().wrapRootsIfNeeded(text.length)
    }

    private fun PsiElement.toTestParseTree(): List<TestParseNode<PsiElement>> {
        val children = generateSequence(firstChild) { it.nextSibling }.flatMap { it.toTestParseTree() }.toList()
        return listOf(TestParseNode(elementType.toString(), startOffset, startOffset + textLength, this, children))
    }
}
