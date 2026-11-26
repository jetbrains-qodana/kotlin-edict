package org.jetbrains.kotlin.psi.impl

import com.intellij.lang.ASTNode
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtCompanionBlock
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtElementImplStub
import org.jetbrains.kotlin.psi.KtVisitor
import org.jetbrains.kotlin.psi.stubs.KotlinPlaceHolderStub

internal class KtCompanionBlockImpl : KtElementImplStub<KotlinPlaceHolderStub<KtCompanionBlock>>, KtCompanionBlock {
    constructor(node: ASTNode) : super(node)
    constructor(stub: KotlinPlaceHolderStub<KtCompanionBlock>) : super(stub, KtNodeTypes.COMPANION_BLOCK)

    override val body: KtClassBody get() = TODO()

    override fun getDeclarations(): List<KtDeclaration> = body.declarations

    override fun <R, D> accept(visitor: KtVisitor<R, D>, data: D): R = visitor.visitCompanionBlock(this, data)
}
