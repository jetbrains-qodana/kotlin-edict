package org.jetbrains.kotlin.analysis.api.fir.symbols.pointers

import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbol
import org.jetbrains.kotlin.analysis.api.symbols.markers.KaDeclarationContainerSymbol
import org.jetbrains.kotlin.analysis.api.symbols.pointers.KaSymbolPointer
import org.jetbrains.kotlin.fir.FirSession
import org.jetbrains.kotlin.fir.scopes.FirScope

internal abstract class KaFirMemberSymbolPointer<S : KaSymbol>(
    private val ownerPointer: KaSymbolPointer<KaDeclarationContainerSymbol>,
    private val isStatic: Boolean = false,
    originalSymbol: S?,
) : KaFirCachedSymbolPointer<S>(originalSymbol) {
    context(analysisSession: KaFirSession)
    protected abstract fun chooseCandidateAndCreateSymbol(candidates: FirScope, firSession: FirSession): S?
}
