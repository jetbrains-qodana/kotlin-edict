package org.jetbrains.kotlin.psi.stubs.elements

import com.intellij.lang.ASTNode
import com.intellij.psi.PsiElement
import com.intellij.psi.tree.IFileElementType
import org.jetbrains.kotlin.idea.KotlinLanguage

object KtFileElementType : IFileElementType(KtFileElementType.NAME, KotlinLanguage.INSTANCE) {
    internal const val NAME: String = "kotlin.FILE"

    override fun doParseContents(chameleon: ASTNode, psi: PsiElement): ASTNode? = error("Parsing is not modeled")
}
