package org.jetbrains.kotlin.psi.stubs.impl

import com.intellij.psi.stubs.StubElement
import com.intellij.psi.stubs.StubInputStream
import com.intellij.psi.stubs.StubOutputStream
import com.intellij.util.io.StringRef
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.psi.KtEnumEntrySuperclassReferenceExpression
import org.jetbrains.kotlin.psi.KtImplementationDetail
import org.jetbrains.kotlin.psi.stubs.KotlinEnumEntrySuperclassReferenceExpressionStub
import org.jetbrains.kotlin.psi.stubs.KotlinStubElement
import org.jetbrains.kotlin.psi.stubs.factories.KtStubSerializingElementFactory

@OptIn(KtImplementationDetail::class)
class KotlinEnumEntrySuperclassReferenceExpressionStubImpl(
    parent: StubElement<*>?,
    private val referencedNameRef: StringRef,
) : KotlinStubBaseImpl<KtEnumEntrySuperclassReferenceExpression>(parent, KtNodeTypes.ENUM_ENTRY_SUPERCLASS_REFERENCE_EXPRESSION),
    KotlinEnumEntrySuperclassReferenceExpressionStub {
    override val referencedName: String get() = referencedNameRef.string

    @KtImplementationDetail
    override fun copyInto(newParent: StubElement<*>?): KotlinEnumEntrySuperclassReferenceExpressionStubImpl =
        KotlinEnumEntrySuperclassReferenceExpressionStubImpl(newParent, referencedNameRef)

    @KtImplementationDetail
    override fun isEquivalentTo(other: KotlinStubElement<*>): Boolean =
        other is KotlinEnumEntrySuperclassReferenceExpressionStubImpl && other.referencedNameRef == referencedNameRef
}

@OptIn(KtImplementationDetail::class)
internal object KtEnumEntrySuperclassReferenceExpressionStubSerializingElementFactory :
    KtStubSerializingElementFactory<KotlinEnumEntrySuperclassReferenceExpressionStubImpl, KtEnumEntrySuperclassReferenceExpression>(
        type = KtNodeTypes.ENUM_ENTRY_SUPERCLASS_REFERENCE_EXPRESSION,
    ) {
    override fun createPsi(stub: KotlinEnumEntrySuperclassReferenceExpressionStubImpl): KtEnumEntrySuperclassReferenceExpression =
        KtEnumEntrySuperclassReferenceExpression(stub)

    override fun createStub(
        psi: KtEnumEntrySuperclassReferenceExpression,
        parentStub: StubElement<*>?,
    ): KotlinEnumEntrySuperclassReferenceExpressionStubImpl =
        KotlinEnumEntrySuperclassReferenceExpressionStubImpl(parentStub, StringRef.fromString(psi.getReferencedName())!!)

    override fun serialize(stub: KotlinEnumEntrySuperclassReferenceExpressionStubImpl, dataStream: StubOutputStream) {
        dataStream.writeName(stub.referencedName)
    }

    override fun deserialize(
        dataStream: StubInputStream,
        parentStub: StubElement<*>?,
    ): KotlinEnumEntrySuperclassReferenceExpressionStubImpl =
        KotlinEnumEntrySuperclassReferenceExpressionStubImpl(parentStub, dataStream.readName()!!)
}
