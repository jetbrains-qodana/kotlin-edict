package org.jetbrains.kotlin.psi.impl

import com.intellij.lang.ASTNode
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtCompanionBlock
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtElementImplStub
import org.jetbrains.kotlin.psi.KtImplementationDetail
import org.jetbrains.kotlin.psi.KtVisitor
import org.jetbrains.kotlin.psi.stubs.KotlinPlaceHolderStub

@KtImplementationDetail
class KtCompanionBlockImpl : KtElementImplStub<KotlinPlaceHolderStub<KtCompanionBlockImpl>>, KtCompanionBlock {
    constructor(node: ASTNode) : super(node)
    constructor(stub: KotlinPlaceHolderStub<KtCompanionBlockImpl>) : super(stub, KtNodeTypes.COMPANION_BLOCK)

    override val body: KtClassBody
        get() = getRequiredStubOrPsiChild(KtNodeTypes.CLASS_BODY, KtClassBody::class.java)

    override fun getDeclarations(): List<KtDeclaration> = body.declarations

    override fun <R, D> accept(visitor: KtVisitor<R, D>, data: D): R = error("Visitor dispatch is not modeled")
}
