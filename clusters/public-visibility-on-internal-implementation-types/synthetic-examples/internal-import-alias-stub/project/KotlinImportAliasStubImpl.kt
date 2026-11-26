package org.jetbrains.kotlin.psi.stubs.impl

import com.intellij.psi.stubs.StubElement
import com.intellij.psi.stubs.StubInputStream
import com.intellij.psi.stubs.StubOutputStream
import com.intellij.util.io.StringRef
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.psi.KtImplementationDetail
import org.jetbrains.kotlin.psi.KtImportAlias
import org.jetbrains.kotlin.psi.stubs.KotlinImportAliasStub
import org.jetbrains.kotlin.psi.stubs.KotlinStubElement
import org.jetbrains.kotlin.psi.stubs.factories.KtStubSerializingElementFactory

@OptIn(KtImplementationDetail::class)
internal class KotlinImportAliasStubImpl(
    parent: StubElement<*>?,
    private val name: StringRef?,
) : KotlinStubBaseImpl<KtImportAlias>(parent, KtNodeTypes.IMPORT_ALIAS), KotlinImportAliasStub {
    override fun getName(): String? = StringRef.toString(name)

    @KtImplementationDetail
    override fun copyInto(newParent: StubElement<*>?): KotlinImportAliasStubImpl = KotlinImportAliasStubImpl(newParent, name)

    @KtImplementationDetail
    override fun isEquivalentTo(other: KotlinStubElement<*>): Boolean = other is KotlinImportAliasStubImpl && other.name == name
}

@OptIn(KtImplementationDetail::class)
internal object KtImportAliasStubSerializingElementFactory :
    KtStubSerializingElementFactory<KotlinImportAliasStubImpl, KtImportAlias>(type = KtNodeTypes.IMPORT_ALIAS) {
    override fun createPsi(stub: KotlinImportAliasStubImpl): KtImportAlias = KtImportAlias(stub)

    override fun createStub(psi: KtImportAlias, parentStub: StubElement<*>?): KotlinImportAliasStubImpl =
        KotlinImportAliasStubImpl(parent = parentStub, name = StringRef.fromString(psi.name))

    override fun serialize(stub: KotlinImportAliasStubImpl, dataStream: StubOutputStream) {
        dataStream.writeName(stub.name)
    }

    override fun deserialize(dataStream: StubInputStream, parentStub: StubElement<*>?): KotlinImportAliasStubImpl =
        KotlinImportAliasStubImpl(parent = parentStub, name = dataStream.readName())
}
