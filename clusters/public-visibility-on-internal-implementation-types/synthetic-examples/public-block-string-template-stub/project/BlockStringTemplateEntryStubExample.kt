package org.jetbrains.kotlin.psi.stubs.impl

import com.intellij.psi.stubs.StubElement
import com.intellij.psi.stubs.StubInputStream
import com.intellij.psi.tree.IElementType
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.psi.KtBlockStringTemplateEntry
import org.jetbrains.kotlin.psi.KtElement
import org.jetbrains.kotlin.psi.KtImplementationDetail
import org.jetbrains.kotlin.psi.stubs.KotlinBlockStringTemplateEntryStub
import org.jetbrains.kotlin.psi.stubs.KotlinStubElement

@OptIn(KtImplementationDetail::class)
class KotlinBlockStringTemplateEntryStubImpl(
    parent: StubElement<*>?,
    override val hasMultipleExpressions: Boolean,
    override val text: String,
) : KotlinStubBaseImpl<KtBlockStringTemplateEntry>(parent, KtNodeTypes.LONG_STRING_TEMPLATE_ENTRY),
    KotlinBlockStringTemplateEntryStub {
    @KtImplementationDetail
    override fun copyInto(newParent: StubElement<*>?): KotlinBlockStringTemplateEntryStubImpl =
        KotlinBlockStringTemplateEntryStubImpl(newParent, hasMultipleExpressions, text)

    @KtImplementationDetail
    override fun isEquivalentTo(other: KotlinStubElement<*>): Boolean = TODO()
}

internal abstract class KtStubSerializingElementFactory<Stub : StubElement<Psi>, Psi : KtElement>(
    protected val type: IElementType,
) {
    abstract fun deserialize(dataStream: StubInputStream, parentStub: StubElement<*>?): Stub
}

@OptIn(KtImplementationDetail::class)
internal object KtBlockStringTemplateEntryStubSerializingElementFactory :
    KtStubSerializingElementFactory<KotlinBlockStringTemplateEntryStubImpl, KtBlockStringTemplateEntry>(
        type = KtNodeTypes.LONG_STRING_TEMPLATE_ENTRY,
    ) {
    override fun deserialize(dataStream: StubInputStream, parentStub: StubElement<*>?): KotlinBlockStringTemplateEntryStubImpl =
        KotlinBlockStringTemplateEntryStubImpl(
            parent = parentStub,
            hasMultipleExpressions = dataStream.readBoolean(),
            text = dataStream.readUTFFast(),
        )
}
