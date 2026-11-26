package org.jetbrains.kotlin.psi.stubs.impl

import com.intellij.psi.stubs.StubElement
import com.intellij.psi.tree.IElementType
import com.intellij.util.io.StringRef
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.psi.KtElement
import org.jetbrains.kotlin.psi.KtImplementationDetail
import org.jetbrains.kotlin.psi.KtImportDirective
import org.jetbrains.kotlin.psi.stubs.KotlinImportDirectiveStub
import org.jetbrains.kotlin.psi.stubs.KotlinStubElement

@OptIn(KtImplementationDetail::class)
internal class KotlinImportDirectiveStubImpl(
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
    override fun isEquivalentTo(other: KotlinStubElement<*>): Boolean = TODO()
}

internal abstract class KtStubSerializingElementFactory<Stub : StubElement<Psi>, Psi : KtElement>(
    protected val type: IElementType,
) {
    abstract fun createStub(psi: Psi, parentStub: StubElement<*>?): Stub
}

@OptIn(KtImplementationDetail::class)
internal object KtImportDirectiveStubSerializingElementFactory :
    KtStubSerializingElementFactory<KotlinImportDirectiveStubImpl, KtImportDirective>(KtNodeTypes.IMPORT_DIRECTIVE) {
    override fun createStub(psi: KtImportDirective, parentStub: StubElement<*>?): KotlinImportDirectiveStubImpl =
        KotlinImportDirectiveStubImpl(
            parent = parentStub,
            isAllUnder = psi.isAllUnder,
            importedFqNameRef = StringRef.fromString(psi.importedFqName?.asString()),
            isValid = psi.isValidImport,
        )
}
