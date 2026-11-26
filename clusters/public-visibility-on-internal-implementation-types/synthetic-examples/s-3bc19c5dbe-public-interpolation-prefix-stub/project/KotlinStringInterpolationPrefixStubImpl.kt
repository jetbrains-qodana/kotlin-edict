package org.jetbrains.kotlin.psi.stubs.impl

import com.intellij.psi.stubs.StubElement
import com.intellij.psi.stubs.StubInputStream
import com.intellij.psi.stubs.StubOutputStream
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.psi.KtImplementationDetail
import org.jetbrains.kotlin.psi.KtStringInterpolationPrefix
import org.jetbrains.kotlin.psi.stubs.KotlinStringInterpolationPrefixStub
import org.jetbrains.kotlin.psi.stubs.KotlinStubElement
import org.jetbrains.kotlin.psi.stubs.factories.KtStubSerializingElementFactory

@OptIn(KtImplementationDetail::class)

class KotlinStringInterpolationPrefixStubImpl(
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

@OptIn(KtImplementationDetail::class)
internal object KtStringInterpolationPrefixStubSerializingElementFactory :
    KtStubSerializingElementFactory<KotlinStringInterpolationPrefixStubImpl, KtStringInterpolationPrefix>(
        type = KtNodeTypes.STRING_INTERPOLATION_PREFIX,
    ) {
    override fun createPsi(stub: KotlinStringInterpolationPrefixStubImpl): KtStringInterpolationPrefix =
        KtStringInterpolationPrefix(stub)

    override fun createStub(
        psi: KtStringInterpolationPrefix,
        parentStub: StubElement<*>?,
    ): KotlinStringInterpolationPrefixStubImpl =
        KotlinStringInterpolationPrefixStubImpl(parentStub, psi.interpolationPrefixElement?.textLength ?: 0)

    override fun serialize(stub: KotlinStringInterpolationPrefixStubImpl, dataStream: StubOutputStream) {
        dataStream.writeVarInt(stub.dollarSignCount)
    }

    override fun deserialize(
        dataStream: StubInputStream,
        parentStub: StubElement<*>?,
    ): KotlinStringInterpolationPrefixStubImpl =
        KotlinStringInterpolationPrefixStubImpl(parentStub, dataStream.readVarInt())
}
