package org.jetbrains.kotlin.analysis.api.fir.types

import org.jetbrains.kotlin.analysis.api.KaImplementationDetail
import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.analysis.api.fir.KaSymbolByFirBuilder
import org.jetbrains.kotlin.analysis.api.fir.utils.toKaSubstitutor
import org.jetbrains.kotlin.analysis.api.lifetime.KaLifetimeOwner
import org.jetbrains.kotlin.analysis.api.lifetime.KaLifetimeToken
import org.jetbrains.kotlin.analysis.api.lifetime.assertIsValidAndAccessible
import org.jetbrains.kotlin.analysis.api.types.KaSubstitutor
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.fir.resolve.substitution.ChainedSubstitutor
import org.jetbrains.kotlin.fir.resolve.substitution.ConeSubstitutor

internal abstract class AbstractKaFirSubstitutor<T : ConeSubstitutor>(
    val substitutor: T,
    override val analysisSession: KaFirSession,
) : KaSubstitutor, KaFirSessionBoundOwner {
    override fun substituteOrNull(type: KaType): KaType? = entryPointImplementation {
        require(type is KaFirType)
        substitutor.substituteOrNull(type.coneType)?.let { firSymbolBuilder.typeBuilder.buildKtType(it) }
    }
}

internal class KaFirChainedSubstitutor(
    substitutor: ChainedSubstitutor,
    analysisSession: KaFirSession,
) : AbstractKaFirSubstitutor<ChainedSubstitutor>(substitutor, analysisSession), KaChainedSubstitutor {
    override val first: KaSubstitutor
        get() = entryPointImplementation { substitutor.first.toKaSubstitutor() }
}

@SubclassOptInRequired(KaImplementationDetail::class)
internal interface KaChainedSubstitutor : KaSubstitutor {
    val first: KaSubstitutor
}

internal interface KaFirSessionBoundOwner : KaLifetimeOwner {
    val analysisSession: KaFirSession

    override val token: KaLifetimeToken
        get() = analysisSession.token
}

context(analysisSession: KaFirSession)
internal val firSymbolBuilder: KaSymbolByFirBuilder
    get() = analysisSession.firSymbolBuilder

internal inline fun <Result> KaFirSessionBoundOwner.entryPointImplementation(action: context(KaFirSession) () -> Result): Result {
    assertIsValidAndAccessible()
    return action(analysisSession)
}
