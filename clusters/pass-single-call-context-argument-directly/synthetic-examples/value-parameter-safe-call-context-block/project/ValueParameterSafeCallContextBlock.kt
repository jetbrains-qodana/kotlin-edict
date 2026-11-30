package edict.examples.valueparameter

internal class KaFirValueParameterSymbol private constructor(
    override val backingPsi: KtParameter?,
    override val analysisSession: KaFirSession,
    override val lazyFirSymbol: Lazy<FirValueParameterSymbol>,
) : KaValueParameterSymbol(), KaFirKtBasedSymbol<KtParameter, FirValueParameterSymbol> {
    override val returnType: KaType
        get() = withValidityAssertion {
            context(analysisSession) { backingPsi?.inferReturnTypeByPsi() }?.let { return it }

            val returnType = firSymbol.resolvedReturnType
            if (firSymbol.isVararg) {
                builder.typeBuilder.buildKtType(returnType.varargElementType())
            } else {
                builder.typeBuilder.buildKtType(returnType)
            }
        }
}

context(analysisSession: KaFirSession)
internal fun KtDeclaration.inferReturnTypeByPsi(): KaType? = TODO()

internal interface KtDeclaration
internal interface KtParameter : KtDeclaration
internal interface KaType
internal interface ConeKotlinType
internal class KaFirSession(val firSymbolBuilder: KaSymbolByFirBuilder)

internal interface KaLifetimeOwner {
    fun assertIsValidAndAccessible()
}

internal inline fun <R> KaLifetimeOwner.withValidityAssertion(action: () -> R): R {
    assertIsValidAndAccessible()
    return action()
}

internal abstract class KaValueParameterSymbol : KaLifetimeOwner {
    abstract val returnType: KaType
    override fun assertIsValidAndAccessible(): Unit = TODO()
}

internal interface KaFirKtBasedSymbol<out P : KtDeclaration, out S : FirBasedSymbol> {
    val backingPsi: P?
    val analysisSession: KaFirSession
    val lazyFirSymbol: Lazy<S>
    val firSymbol: S get() = lazyFirSymbol.value
    val builder: KaSymbolByFirBuilder get() = analysisSession.firSymbolBuilder
}

internal interface FirBasedSymbol
internal class FirValueParameterSymbol(val resolvedReturnType: ConeKotlinType, val isVararg: Boolean) : FirBasedSymbol
internal class KaSymbolByFirBuilder(val typeBuilder: TypeBuilder)
internal interface TypeBuilder {
    fun buildKtType(type: ConeKotlinType): KaType
}

private fun ConeKotlinType.varargElementType(): ConeKotlinType = TODO()
