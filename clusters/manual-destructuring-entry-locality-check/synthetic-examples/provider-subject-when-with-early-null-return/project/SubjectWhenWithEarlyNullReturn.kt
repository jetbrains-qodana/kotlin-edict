package org.jetbrains.kotlin.analysis.api.fir.symbols

import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.analysis.api.symbols.KaVariableSymbol
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtDestructuringDeclarationEntry

private fun entrySymbolIfAttached(
    entry: KtDestructuringDeclarationEntry,
    session: KaFirSession,
    cache: MutableMap<KtDestructuringDeclarationEntry, KaVariableSymbol>,
): KaVariableSymbol? {
    val symbol = when (entry.destructuringDeclaration.parent) {
        null -> return null
        is KtClassBody -> KaFirKotlinPropertySymbol.create(entry, analysisSession = session)
        else -> KaFirLocalVariableSymbol(entry, session)
    }
    cache[entry] = symbol
    return symbol
}
