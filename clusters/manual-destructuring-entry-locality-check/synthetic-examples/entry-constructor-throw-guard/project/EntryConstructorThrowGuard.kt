package org.jetbrains.kotlin.analysis.api.fir.symbols

import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtDestructuringDeclarationEntry

internal class KaFirLocalVariableSymbol {
    constructor(declaration: KtDestructuringDeclarationEntry, session: KaFirSession) {
        val destructuring = declaration.destructuringDeclaration
        if (destructuring.parent is KtClassBody) {
            throw IllegalArgumentException("A member destructuring entry is not a local variable")
        }
    }
}
