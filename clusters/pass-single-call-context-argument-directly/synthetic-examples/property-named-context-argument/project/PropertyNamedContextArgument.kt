package example.propertysymbol

internal interface KaType
internal class KaFirSession
internal interface KaLifetimeOwner

internal inline fun <R> KaLifetimeOwner.withValidityAssertion(action: () -> R): R = action()

internal interface KtElement
internal interface KtDeclaration : KtElement
internal interface KtCallableDeclaration : KtDeclaration

context(analysisSession: KaFirSession)
internal fun KtDeclaration.inferReturnTypeByPsi(): KaType? = TODO()

internal abstract class KaKotlinPropertySymbol : KaLifetimeOwner
internal abstract class FirBasedSymbol<D>
internal class FirProperty
internal sealed class FirPropertySymbol : FirBasedSymbol<FirProperty>()

internal interface KaFirKtBasedSymbol<out P : KtElement, out S : FirBasedSymbol<*>> {
    val backingPsi: P?
    val analysisSession: KaFirSession
    val lazyFirSymbol: Lazy<S>
}

internal sealed class KaFirKotlinPropertySymbol<P : KtCallableDeclaration>(
    final override val backingPsi: P?,
    final override val analysisSession: KaFirSession,
    final override val lazyFirSymbol: Lazy<FirPropertySymbol>,
) : KaKotlinPropertySymbol(), KaFirKtBasedSymbol<P, FirPropertySymbol> {
    val returnTypeByPsi: KaType?
        get() = withValidityAssertion { backingPsi?.inferReturnTypeByPsi(analysisSession = analysisSession) }
}
