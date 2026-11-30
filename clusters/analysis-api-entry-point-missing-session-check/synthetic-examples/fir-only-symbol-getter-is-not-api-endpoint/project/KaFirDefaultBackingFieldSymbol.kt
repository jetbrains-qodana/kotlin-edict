package org.jetbrains.kotlin.analysis.api.fir.symbols

import org.jetbrains.kotlin.fir.symbols.impl.FirBackingFieldSymbol

internal abstract class KaFirDefaultBackingFieldSymbol(
    private val backingOwningProperty: KaFirKotlinPropertySymbol<*>,
) : KaFirSymbol<FirBackingFieldSymbol> {
    override val firSymbol: FirBackingFieldSymbol
        get() = backingOwningProperty.firSymbol.backingFieldSymbol!!
}
