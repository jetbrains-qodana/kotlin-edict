package org.jetbrains.kotlin.analysis.api.fir.symbols

import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.analysis.api.symbols.KaVariableSymbol
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtDestructuringDeclarationEntry

private fun entrySymbol(
    entry: KtDestructuringDeclarationEntry,
    session: KaFirSession,
): KaVariableSymbol =
    when (entry.destructuringDeclaration.parent) {
        null -> error("Detached destructuring declaration")
        is KtClassBody -> KaFirKotlinPropertySymbol.create(entry, analysisSession = session)
        else -> KaFirLocalVariableSymbol(entry, session)
    }
