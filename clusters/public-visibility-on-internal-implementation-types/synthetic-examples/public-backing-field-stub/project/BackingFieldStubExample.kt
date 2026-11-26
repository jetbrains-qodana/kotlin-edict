package org.jetbrains.kotlin.psi.stubs.impl

import com.intellij.psi.stubs.StubElement
import com.intellij.psi.tree.IElementType
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.psi.KtBackingField
import org.jetbrains.kotlin.psi.KtElement
import org.jetbrains.kotlin.psi.KtImplementationDetail
import org.jetbrains.kotlin.psi.stubs.KotlinBackingFieldStub
import org.jetbrains.kotlin.psi.stubs.KotlinStubElement

@OptIn(KtImplementationDetail::class)
class KotlinBackingFieldStubImpl(
    parent: StubElement<*>?,
    override val hasInitializer: Boolean,
) : KotlinStubBaseImpl<KtBackingField>(parent, KtNodeTypes.BACKING_FIELD), KotlinBackingFieldStub {
    @KtImplementationDetail
    override fun copyInto(newParent: StubElement<*>?): KotlinBackingFieldStubImpl =
        KotlinBackingFieldStubImpl(parent = newParent, hasInitializer = hasInitializer)

    @KtImplementationDetail
    override fun isEquivalentTo(other: KotlinStubElement<*>): Boolean = TODO()
}

internal abstract class KtStubSerializingElementFactory<Stub : StubElement<Psi>, Psi : KtElement>(
    protected val type: IElementType,
) {
    abstract fun createStub(psi: Psi, parentStub: StubElement<*>?): Stub
}

@OptIn(KtImplementationDetail::class)
internal object KtBackingFieldStubSerializingElementFactory :
    KtStubSerializingElementFactory<KotlinBackingFieldStubImpl, KtBackingField>(type = KtNodeTypes.BACKING_FIELD) {
    override fun createStub(psi: KtBackingField, parentStub: StubElement<*>?): KotlinBackingFieldStubImpl =
        KotlinBackingFieldStubImpl(parent = parentStub, hasInitializer = psi.hasInitializer())
}
