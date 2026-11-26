package org.jetbrains.kotlin.psi.stubs.impl

import com.intellij.psi.stubs.StubElement
import com.intellij.psi.stubs.StubInputStream
import com.intellij.psi.stubs.StubOutputStream
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.psi.KtBackingField
import org.jetbrains.kotlin.psi.KtImplementationDetail
import org.jetbrains.kotlin.psi.stubs.KotlinBackingFieldStub
import org.jetbrains.kotlin.psi.stubs.KotlinStubElement
import org.jetbrains.kotlin.psi.stubs.factories.KtStubSerializingElementFactory

@OptIn(KtImplementationDetail::class)
internal class KotlinBackingFieldStubImpl(
    parent: StubElement<*>?,
    override val hasInitializer: Boolean,
) : KotlinStubBaseImpl<KtBackingField>(parent, KtNodeTypes.BACKING_FIELD), KotlinBackingFieldStub {
    @KtImplementationDetail
    override fun copyInto(newParent: StubElement<*>?): KotlinBackingFieldStubImpl =
        KotlinBackingFieldStubImpl(newParent, hasInitializer)

    @KtImplementationDetail
    override fun isEquivalentTo(other: KotlinStubElement<*>): Boolean =
        other is KotlinBackingFieldStubImpl && other.hasInitializer == hasInitializer
}

@OptIn(KtImplementationDetail::class)
internal object KtBackingFieldStubSerializingElementFactory :
    KtStubSerializingElementFactory<KotlinBackingFieldStubImpl, KtBackingField>(type = KtNodeTypes.BACKING_FIELD) {
    override fun createPsi(stub: KotlinBackingFieldStubImpl): KtBackingField = KtBackingField(stub)

    override fun createStub(psi: KtBackingField, parentStub: StubElement<*>?): KotlinBackingFieldStubImpl =
        KotlinBackingFieldStubImpl(parentStub, psi.hasInitializer())

    override fun serialize(stub: KotlinBackingFieldStubImpl, dataStream: StubOutputStream) {
        dataStream.writeBoolean(stub.hasInitializer)
    }

    override fun deserialize(dataStream: StubInputStream, parentStub: StubElement<*>?): KotlinBackingFieldStubImpl =
        KotlinBackingFieldStubImpl(parentStub, dataStream.readBoolean())
}
