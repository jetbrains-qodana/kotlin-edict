internal fun KaFirKtBasedSymbol<KtDeclaration, FirCallableSymbol<*>>.createReturnType(): KaType =
    context(analysisSession) { backingPsi?.inferReturnTypeByPsi() } ?: firSymbol.returnType(builder)

interface PsiElement
interface KtElement : PsiElement
interface KtDeclaration : KtElement
interface KaType
interface FirDeclaration
interface FirCallableDeclaration : FirDeclaration
abstract class FirBasedSymbol<out D : FirDeclaration>
abstract class FirCallableSymbol<out D : FirCallableDeclaration> : FirBasedSymbol<D>()

internal class KaSymbolByFirBuilder
internal class KaFirSession(val firSymbolBuilder: KaSymbolByFirBuilder)

internal interface KaFirSymbol<out S : FirBasedSymbol<*>> {
    val firSymbol: S
    val analysisSession: KaFirSession
    val builder: KaSymbolByFirBuilder get() = analysisSession.firSymbolBuilder
}

internal interface KaFirPsiSymbol<out P : PsiElement, out S : FirBasedSymbol<*>> : KaFirSymbol<S> {
    val backingPsi: P?
    val lazyFirSymbol: Lazy<S>
    override val firSymbol: S get() = lazyFirSymbol.value
}

internal interface KaFirKtBasedSymbol<out P : KtElement, out S : FirBasedSymbol<*>> : KaFirPsiSymbol<P, S>

context(analysisSession: KaFirSession)
internal fun KtDeclaration.inferReturnTypeByPsi(): KaType? = error("PSI inference omitted")

internal fun FirCallableSymbol<*>.returnType(builder: KaSymbolByFirBuilder): KaType = error("FIR conversion omitted")
