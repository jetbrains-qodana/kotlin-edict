package example.valueparameter

internal interface KaType
internal class KaFirSession
internal interface KtElement
internal interface KtDeclaration : KtElement
internal open class KtParameter : KtDeclaration
internal interface KaLifetimeOwner

internal inline fun <R> KaLifetimeOwner.withValidityAssertion(action: () -> R): R = action()

context(analysisSession: KaFirSession)
internal fun KtDeclaration.inferReturnTypeByPsi(): KaType? = TODO()

internal abstract class KaValueParameterSymbol : KaLifetimeOwner {
    abstract val returnType: KaType
}

internal abstract class FirBasedSymbol<D>
internal class FirValueParameter
internal class ConeKotlinType
internal class FirValueParameterSymbol : FirBasedSymbol<FirValueParameter>() {
    val resolvedReturnType: ConeKotlinType get() = TODO()
    val isVararg: Boolean get() = TODO()
}

internal fun ConeKotlinType.varargElementType(): ConeKotlinType = TODO()

internal class KaSymbolByFirBuilder {
    val typeBuilder: TypeBuilder get() = TODO()

    inner class TypeBuilder {
        fun buildKtType(coneType: ConeKotlinType): KaType = TODO()
    }
}

internal interface KaFirKtBasedSymbol<out P : KtElement, out S : FirBasedSymbol<*>> {
    val backingPsi: P?
    val analysisSession: KaFirSession
    val lazyFirSymbol: Lazy<S>
    val firSymbol: S get() = lazyFirSymbol.value
    val builder: KaSymbolByFirBuilder get() = TODO()
}

internal class KaFirValueParameterSymbol private constructor(
    override val backingPsi: KtParameter?,
    override val analysisSession: KaFirSession,
    override val lazyFirSymbol: Lazy<FirValueParameterSymbol>,
) : KaValueParameterSymbol(), KaFirKtBasedSymbol<KtParameter, FirValueParameterSymbol> {
    override val returnType: KaType
        get() = withValidityAssertion {
            backingPsi?.inferReturnTypeByPsi(analysisSession = analysisSession)?.let { return it }

            val returnType = firSymbol.resolvedReturnType
            if (firSymbol.isVararg) {
                builder.typeBuilder.buildKtType(returnType.varargElementType())
            } else {
                builder.typeBuilder.buildKtType(returnType)
            }
        }
}
