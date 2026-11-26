package org.jetbrains.kotlin.psi.stubs.impl

import com.intellij.psi.stubs.StubElement
import com.intellij.psi.tree.IElementType
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.psi.KtElement
import org.jetbrains.kotlin.psi.KtImplementationDetail
import org.jetbrains.kotlin.psi.KtStringInterpolationPrefix
import org.jetbrains.kotlin.psi.stubs.KotlinStringInterpolationPrefixStub
import org.jetbrains.kotlin.psi.stubs.KotlinStubElement

@OptIn(KtImplementationDetail::class)
internal class KotlinStringInterpolationPrefixStubImpl(
    parent: StubElement<*>?,
    override val dollarSignCount: Int,
) : KotlinStubBaseImpl<KtStringInterpolationPrefix>(parent, KtNodeTypes.STRING_INTERPOLATION_PREFIX),
    KotlinStringInterpolationPrefixStub {
    @KtImplementationDetail
    override fun copyInto(newParent: StubElement<*>?): KotlinStringInterpolationPrefixStubImpl =
        KotlinStringInterpolationPrefixStubImpl(newParent, dollarSignCount)

    @KtImplementationDetail
    override fun isEquivalentTo(other: KotlinStubElement<*>): Boolean =
        other is KotlinStringInterpolationPrefixStubImpl && other.dollarSignCount == dollarSignCount
}

internal abstract class KtStubSerializingElementFactory<Stub : StubElement<Psi>, Psi : KtElement>(
    protected val type: IElementType,
) {
    abstract fun createStub(psi: Psi, parentStub: StubElement<*>?): Stub
}

@OptIn(KtImplementationDetail::class)
internal object KtStringInterpolationPrefixStubSerializingElementFactory :
    KtStubSerializingElementFactory<KotlinStringInterpolationPrefixStubImpl, KtStringInterpolationPrefix>(
        type = KtNodeTypes.STRING_INTERPOLATION_PREFIX,
    ) {
    override fun createStub(
        psi: KtStringInterpolationPrefix,
        parentStub: StubElement<*>?,
    ): KotlinStringInterpolationPrefixStubImpl = KotlinStringInterpolationPrefixStubImpl(
        parent = parentStub,
        dollarSignCount = psi.interpolationPrefixElement?.textLength ?: 0,
    )
}
