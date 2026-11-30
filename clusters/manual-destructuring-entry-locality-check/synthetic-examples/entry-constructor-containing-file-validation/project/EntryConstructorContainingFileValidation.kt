package org.jetbrains.kotlin.analysis.api.fir.symbols

import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.psi.KtDestructuringDeclarationEntry
import org.jetbrains.kotlin.psi.KtFile

internal class KaFirLocalVariableSymbol {
    val packageName: FqName

    constructor(declaration: KtDestructuringDeclarationEntry, session: KaFirSession) {
        val containingFile = declaration.containingFile
        check(containingFile is KtFile)
        packageName = containingFile.packageFqName
    }
}
