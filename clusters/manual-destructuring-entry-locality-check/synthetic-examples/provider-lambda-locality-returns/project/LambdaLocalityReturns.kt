package org.jetbrains.kotlin.analysis.api.fir.symbols

import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.analysis.api.symbols.KaVariableSymbol
import org.jetbrains.kotlin.psi.KtDestructuringDeclarationEntry
import org.jetbrains.kotlin.psi.KtFile

private fun entrySymbol(
    entry: KtDestructuringDeclarationEntry,
    session: KaFirSession,
): KaVariableSymbol = run {
    if (entry.destructuringDeclaration.parent is KtFile) {
        return@run KaFirKotlinPropertySymbol.create(entry, analysisSession = session)
    }
    return@run KaFirLocalVariableSymbol(entry, session)
}
