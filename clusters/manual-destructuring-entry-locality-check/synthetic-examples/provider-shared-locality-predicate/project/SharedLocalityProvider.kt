package org.jetbrains.kotlin.analysis.api.fir.symbols

import com.intellij.psi.PsiElement
import org.jetbrains.kotlin.analysis.api.KaImplementationDetail
import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.analysis.api.fir.components.KaFirSessionComponent
import org.jetbrains.kotlin.analysis.api.lifetime.withValidityAssertion
import org.jetbrains.kotlin.analysis.api.symbols.KaKotlinPropertySymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaVariableSymbol
import org.jetbrains.kotlin.analysis.low.level.api.fir.util.errorWithFirSpecificEntries
import org.jetbrains.kotlin.fir.resolve.providers.FirSymbolProvider
import org.jetbrains.kotlin.psi.*
import org.jetbrains.kotlin.utils.exceptions.withPsiEntry

internal interface KaInternalsSymbolProvider {
    fun symbol(entry: KtDestructuringDeclarationEntry): KaVariableSymbol
}

@OptIn(KaImplementationDetail::class)
internal class KaFirSymbolProvider(
    override val analysisSessionProvider: () -> KaFirSession,
    private val firSymbolProvider: FirSymbolProvider,
) : KaFirSessionComponent(), KaInternalsSymbolProvider {
    override fun symbol(entry: KtDestructuringDeclarationEntry): KaVariableSymbol = withPsiValidityAssertion(entry) {
        when (val parent = entry.parent) {
            is KtDestructuringDeclaration -> {
                if (parent.hasNonLocalEntries) {
                    KaFirKotlinPropertySymbol.create(entry, analysisSession)
                } else {
                    KaFirLocalVariableSymbol(entry, analysisSession)
                }
            }

            else -> errorWithFirSpecificEntries("Unexpected type of parent", psi = entry) {
                withPsiEntry("parent", parent)
            }
        }
    }

    private inline fun <R> withPsiValidityAssertion(psi: PsiElement, action: () -> R): R = withValidityAssertion {
        check(psi.isValid)
        action()
    }
}

internal val KtDestructuringDeclaration.hasNonLocalEntries: Boolean
    get() = when (val container = parent) {
        is KtCodeFragment -> false
        is KtFile, is KtClassBody -> true
        else -> container?.parent is KtScript
    }

private object KaFirKotlinPropertySymbol {
    fun create(declaration: KtDestructuringDeclarationEntry, session: KaFirSession): KaKotlinPropertySymbol = TODO()
}
