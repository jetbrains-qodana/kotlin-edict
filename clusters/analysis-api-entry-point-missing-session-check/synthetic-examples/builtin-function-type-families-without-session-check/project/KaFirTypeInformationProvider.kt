package org.jetbrains.kotlin.analysis.api.fir.components

import org.jetbrains.kotlin.analysis.api.KaImplementationDetail
import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.analysis.api.fir.types.KaFirBuiltinFunctionTypeFamilies
import org.jetbrains.kotlin.analysis.api.lifetime.KaLifetimeOwner
import org.jetbrains.kotlin.analysis.api.lifetime.KaLifetimeToken
import org.jetbrains.kotlin.analysis.api.types.KaBuiltinFunctionTypeFamilies

internal class KaFirTypeInformationProvider(
    override val analysisSessionProvider: () -> KaFirSession
) : KaFirSessionComponent(), KaInternalsTypeInformationProvider {
    override fun builtinFunctionTypeFamilies(): KaBuiltinFunctionTypeFamilies = KaFirBuiltinFunctionTypeFamilies
}

@KaImplementationDetail
@SubclassOptInRequired(KaImplementationDetail::class)
public interface KaInternalsTypeInformationProvider {
    public fun builtinFunctionTypeFamilies(): KaBuiltinFunctionTypeFamilies
}

internal abstract class KaFirSessionComponent : KaFirSessionBoundOwner {
    abstract val analysisSessionProvider: () -> KaFirSession

    final override val analysisSession: KaFirSession
        get() = analysisSessionProvider()
}

internal interface KaFirSessionBoundOwner : KaLifetimeOwner {
    val analysisSession: KaFirSession

    override val token: KaLifetimeToken
        get() = analysisSession.token
}
