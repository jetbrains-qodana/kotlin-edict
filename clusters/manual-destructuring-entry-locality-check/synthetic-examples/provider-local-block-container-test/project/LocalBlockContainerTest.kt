package org.jetbrains.kotlin.analysis.api.fir.symbols

import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.analysis.api.symbols.KaVariableSymbol
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtDestructuringDeclarationEntry

private fun entrySymbol(
    entry: KtDestructuringDeclarationEntry,
    session: KaFirSession,
): KaVariableSymbol =
    if (entry.destructuringDeclaration.parent is KtBlockExpression) {
        KaFirLocalVariableSymbol(entry, session)
    } else {
        KaFirKotlinPropertySymbol.create(entry, analysisSession = session)
    }
