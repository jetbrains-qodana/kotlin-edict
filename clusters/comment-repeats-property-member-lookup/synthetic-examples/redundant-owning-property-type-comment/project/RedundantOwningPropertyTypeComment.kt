package edict.examples.propertytypelookup

internal interface KaType
internal interface KtCallableDeclaration
internal interface KtPropertyAccessor

internal abstract class FirPropertyAccessorSymbol {
    abstract val returnType: KaType
}

internal sealed class KaFirKotlinPropertySymbol<P : KtCallableDeclaration>(val returnTypeByPsi: KaType?)

internal interface KaLifetimeToken {
    fun assertIsValidAndAccessible()
}

internal interface KaLifetimeOwner {
    val token: KaLifetimeToken
}

internal inline fun <Result> KaLifetimeOwner.withValidityAssertion(action: () -> Result): Result {
    token.assertIsValidAndAccessible()
    return action()
}

internal interface KaFirKtBasedSymbol<out Psi, out FirSymbol> : KaLifetimeOwner {
    val backingPsi: Psi?
    val firSymbol: FirSymbol
}

internal fun KaFirKtBasedSymbol<KtPropertyAccessor, FirPropertyAccessorSymbol>.createReturnType(): KaType =
    firSymbol.returnType

internal sealed interface KaFirBasePropertyAccessorSymbol : KaFirKtBasedSymbol<KtPropertyAccessor, FirPropertyAccessorSymbol> {
    val owningKaProperty: KaFirKotlinPropertySymbol<*>

    val returnTypeImpl: KaType
        get() = withValidityAssertion { createReturnType() }
}

internal interface KaFirBasePropertyGetterSymbol : KaFirBasePropertyAccessorSymbol {
    // A getter has the type of its property
    override val returnTypeImpl: KaType
        get() = withValidityAssertion { owningKaProperty.returnTypeByPsi ?: createReturnType() }
}
