package org.jetbrains.kotlin.analysis.api.fir.components

import org.jetbrains.kotlin.analysis.api.KaImplementationDetail
import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.analysis.api.fir.utils.ValidityAwareCachedValue
import org.jetbrains.kotlin.analysis.api.fir.utils.cached
import org.jetbrains.kotlin.analysis.api.lifetime.KaLifetimeOwner
import org.jetbrains.kotlin.analysis.api.lifetime.KaLifetimeToken
import org.jetbrains.kotlin.analysis.api.lifetime.assertIsValidAndAccessible
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.fir.BuiltinTypes
import org.jetbrains.kotlin.fir.types.impl.FirImplicitBuiltinTypeRef

internal class KaFirTypeProvider(
    override val analysisSessionProvider: () -> KaFirSession,
) : KaFirSessionComponent(), KaInternalsTypeProvider {
    private val cachedBuiltinTypes: KaBuiltinTypes by lazy {
        KaFirBuiltInTypes(analysisSession.resolutionFacade.useSiteFirSession.builtinTypes, analysisSession)
    }

    override fun builtinTypes(): KaBuiltinTypes = entryPointImplementation { cachedBuiltinTypes }
}

@KaImplementationDetail
@SubclassOptInRequired(KaImplementationDetail::class)
public interface KaInternalsTypeProvider {
    public fun builtinTypes(): KaBuiltinTypes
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

internal inline fun <R> KaFirSessionBoundOwner.entryPointImplementation(action: context(KaFirSession) () -> R): R {
    assertIsValidAndAccessible()
    return action(analysisSession)
}

@SubclassOptInRequired(KaImplementationDetail::class)
public interface KaBuiltinTypes : KaLifetimeOwner {
    public val int: KaType
}

@SubclassOptInRequired(KaImplementationDetail::class)
public abstract class LegacyKaBuiltinTypes : KaBuiltinTypes {
    public abstract override val int: KaType
}

internal class KaFirBuiltInTypes(
    builtinTypes: BuiltinTypes,
    override val analysisSession: KaFirSession,
) : LegacyKaBuiltinTypes(), KaFirSessionBoundOwner {
    override val int: KaType by cachedBuiltin(builtinTypes.intType)

    private fun cachedBuiltin(builtinTypeRef: FirImplicitBuiltinTypeRef): ValidityAwareCachedValue<KaType> = cached {
        analysisSession.firSymbolBuilder.typeBuilder.buildKtType(builtinTypeRef)
    }
}
