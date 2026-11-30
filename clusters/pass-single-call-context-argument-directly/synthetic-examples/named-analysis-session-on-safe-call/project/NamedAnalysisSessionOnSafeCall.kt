package examples.contextarguments

internal interface PsiElement
internal interface KtElement : PsiElement
internal interface KtDeclaration : KtElement
internal interface KaType
internal interface FirDeclaration
internal interface FirCallableDeclaration : FirDeclaration
internal abstract class FirBasedSymbol<out Declaration : FirDeclaration>
internal abstract class FirCallableSymbol<out Declaration : FirCallableDeclaration> : FirBasedSymbol<Declaration>()
internal class KaSymbolByFirBuilder
internal class KaFirSession(val firSymbolBuilder: KaSymbolByFirBuilder)

internal interface KaFirSymbol<out Symbol : FirBasedSymbol<*>> {
    val firSymbol: Symbol
    val analysisSession: KaFirSession
    val builder: KaSymbolByFirBuilder get() = analysisSession.firSymbolBuilder
}

internal interface KaFirPsiSymbol<out Psi : PsiElement, out Symbol : FirBasedSymbol<*>> : KaFirSymbol<Symbol> {
    val backingPsi: Psi?
    val lazyFirSymbol: Lazy<Symbol>
    override val firSymbol: Symbol get() = lazyFirSymbol.value
}

internal interface KaFirKtBasedSymbol<out Psi : KtElement, out Symbol : FirBasedSymbol<*>> : KaFirPsiSymbol<Psi, Symbol>

context(analysisSession: KaFirSession)
internal fun KtDeclaration.inferReturnTypeByPsi(): KaType? = TODO()

internal fun FirCallableSymbol<*>.returnType(builder: KaSymbolByFirBuilder): KaType = TODO()

internal fun KaFirKtBasedSymbol<KtDeclaration, FirCallableSymbol<*>>.createReturnType(): KaType =
    backingPsi?.inferReturnTypeByPsi(analysisSession = analysisSession) ?: firSymbol.returnType(builder)
