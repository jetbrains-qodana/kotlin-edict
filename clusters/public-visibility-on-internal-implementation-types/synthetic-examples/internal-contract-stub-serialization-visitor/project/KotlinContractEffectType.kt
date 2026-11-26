package org.jetbrains.kotlin.psi.stubs.impl

import com.intellij.psi.stubs.StubOutputStream
import org.jetbrains.kotlin.contracts.description.KtContractDescriptionElement
import org.jetbrains.kotlin.contracts.description.KtContractDescriptionVisitor
import org.jetbrains.kotlin.contracts.description.KtReturnsEffectDeclaration
import org.jetbrains.kotlin.psi.stubs.StubUtils.writeNullableCollection

internal class KotlinContractSerializationVisitor(val dataStream: StubOutputStream) :
    KtContractDescriptionVisitor<Unit, Nothing?, KotlinTypeBean, Nothing?>() {
    override fun visitReturnsEffectDeclaration(returnsEffect: KtReturnsEffectDeclaration<KotlinTypeBean, Nothing?>, data: Nothing?) {
        dataStream.writeVarInt(KotlinContractEffectType.RETURNS.ordinal)
        dataStream.writeName(returnsEffect.value.name)
    }
}

enum class KotlinContractEffectType {
    CALLS,
    RETURNS,
}

internal object StubUtils {
    @JvmStatic
    internal fun StubOutputStream.writeContract(contract: List<KtContractDescriptionElement<KotlinTypeBean, Nothing?>>?) {
        writeNullableCollection(contract) { effect ->
            effect.accept(KotlinContractSerializationVisitor(this), null)
        }
    }
}
