package examples.contextarguments

internal interface PsiElement
internal interface KtElement : PsiElement
internal interface KtDeclaration : KtElement
internal interface KtCallableDeclaration : KtDeclaration
internal interface KaType
internal interface FirDeclaration
internal interface FirProperty : FirDeclaration
internal abstract class FirBasedSymbol<out Declaration : FirDeclaration>
internal abstract class FirPropertySymbol : FirBasedSymbol<FirProperty>()

internal interface KaLifetimeToken { fun assertIsValidAndAccessible() }
internal interface KaLifetimeOwner { val token: KaLifetimeToken }
internal class KaFirSession(val token: KaLifetimeToken)

internal inline fun <Result> KaLifetimeOwner.withValidityAssertion(action: () -> Result): Result {
    token.assertIsValidAndAccessible()
    return action()
}

internal abstract class KaKotlinPropertySymbol : KaLifetimeOwner
internal interface KaFirSymbol<out Symbol : FirBasedSymbol<*>> : KaLifetimeOwner {
    val analysisSession: KaFirSession
    override val token: KaLifetimeToken get() = analysisSession.token
}
internal interface KaFirPsiSymbol<out Psi : PsiElement, out Symbol : FirBasedSymbol<*>> : KaFirSymbol<Symbol> {
    val backingPsi: Psi?
    val lazyFirSymbol: Lazy<Symbol>
}
internal interface KaFirKtBasedSymbol<out Psi : KtElement, out Symbol : FirBasedSymbol<*>> : KaFirPsiSymbol<Psi, Symbol>

context(analysisSession: KaFirSession)
internal fun KtDeclaration.inferReturnTypeByPsi(): KaType? = TODO()

internal sealed class KaFirKotlinPropertySymbol<Psi : KtCallableDeclaration>(
    final override val backingPsi: Psi?,
    final override val analysisSession: KaFirSession,
    final override val lazyFirSymbol: Lazy<FirPropertySymbol>,
) : KaKotlinPropertySymbol(), KaFirKtBasedSymbol<Psi, FirPropertySymbol> {
    val returnTypeByPsi: KaType?
        get() = withValidityAssertion { context(analysisSession) { backingPsi?.inferReturnTypeByPsi() } }
}
