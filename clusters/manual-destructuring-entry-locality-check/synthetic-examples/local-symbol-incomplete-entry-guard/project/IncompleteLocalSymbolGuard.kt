package org.jetbrains.kotlin.analysis.api.fir.symbols

import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtDestructuringDeclaration
import org.jetbrains.kotlin.psi.KtDestructuringDeclarationEntry
import org.jetbrains.kotlin.psi.KtScript

internal abstract class KaLocalVariableSymbol

internal sealed class KaFirLocalOrErrorVariableSymbol(
    val backingPsi: KtDeclaration?,
    val analysisSession: KaFirSession,
) : KaLocalVariableSymbol()

internal class KaFirLocalVariableSymbol : KaFirLocalOrErrorVariableSymbol {
    constructor(declaration: KtDestructuringDeclarationEntry, session: KaFirSession) : super(declaration, session) {
        val parent = declaration.parent
        assert(parent is KtDestructuringDeclaration)
        assert(parent.parent?.parent !is KtScript)
    }
}
