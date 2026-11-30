package org.jetbrains.kotlin.analysis.api.fir.symbols

import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.analysis.api.symbols.KaVariableSymbol
import org.jetbrains.kotlin.psi.KtDestructuringDeclarationEntry
import org.jetbrains.kotlin.psi.KtFile

private fun entrySymbol(
    entry: KtDestructuringDeclarationEntry,
    session: KaFirSession,
): KaVariableSymbol {
    if (entry.destructuringDeclaration.parent is KtFile) {
        return KaFirKotlinPropertySymbol.create(entry, analysisSession = session)
    }
    return KaFirLocalVariableSymbol(entry, session)
}
