package org.jetbrains.kotlin.psi.stubs.impl

import com.intellij.psi.stubs.StubElement
import com.intellij.psi.stubs.StubInputStream
import com.intellij.psi.stubs.StubOutputStream
import com.intellij.util.io.StringRef
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.psi.KtImplementationDetail
import org.jetbrains.kotlin.psi.KtImportDirective
import org.jetbrains.kotlin.psi.stubs.KotlinImportDirectiveStub
import org.jetbrains.kotlin.psi.stubs.KotlinStubElement
import org.jetbrains.kotlin.psi.stubs.factories.KtStubSerializingElementFactory

@OptIn(KtImplementationDetail::class)
class KotlinImportDirectiveStubImpl(
    parent: StubElement<*>?,
    override val isAllUnder: Boolean,
    private val importedFqNameRef: StringRef?,
    override val isValid: Boolean,
) : KotlinStubBaseImpl<KtImportDirective>(parent, KtNodeTypes.IMPORT_DIRECTIVE), KotlinImportDirectiveStub {
    override val importedFqName: FqName?
        get() = importedFqNameRef?.string?.let(::FqName)

    @KtImplementationDetail
    override fun copyInto(newParent: StubElement<*>?): KotlinImportDirectiveStubImpl =
        KotlinImportDirectiveStubImpl(newParent, isAllUnder, importedFqNameRef, isValid)

    @KtImplementationDetail
    override fun isEquivalentTo(other: KotlinStubElement<*>): Boolean =
        other is KotlinImportDirectiveStubImpl && other.isAllUnder == isAllUnder &&
                other.importedFqNameRef == importedFqNameRef && other.isValid == isValid
}

@OptIn(KtImplementationDetail::class)
internal object KtImportDirectiveStubSerializingElementFactory :
    KtStubSerializingElementFactory<KotlinImportDirectiveStubImpl, KtImportDirective>(type = KtNodeTypes.IMPORT_DIRECTIVE) {
    override fun createPsi(stub: KotlinImportDirectiveStubImpl): KtImportDirective = KtImportDirective(stub)

    override fun createStub(psi: KtImportDirective, parentStub: StubElement<*>?): KotlinImportDirectiveStubImpl =
        KotlinImportDirectiveStubImpl(
            parentStub, psi.isAllUnder, StringRef.fromString(psi.importedFqName?.asString()), psi.isValidImport,
        )

    override fun serialize(stub: KotlinImportDirectiveStubImpl, dataStream: StubOutputStream) {
        dataStream.writeBoolean(stub.isAllUnder)
        dataStream.writeName(stub.importedFqName?.asString())
        dataStream.writeBoolean(stub.isValid)
    }

    override fun deserialize(dataStream: StubInputStream, parentStub: StubElement<*>?): KotlinImportDirectiveStubImpl =
        KotlinImportDirectiveStubImpl(parentStub, dataStream.readBoolean(), dataStream.readName(), dataStream.readBoolean())
}
