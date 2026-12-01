package org.jetbrains.kotlin.analysis.api.fir.utils

import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.analysis.api.types.builtinTypes
import org.jetbrains.kotlin.psi.KtDeclarationWithReturnType
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPropertyAccessor

internal fun KtDeclarationWithReturnType.inferReturnTypeByPsi(analysisSession: KaFirSession): KaType? {
    fun KtDeclarationWithReturnType.isPropertyGetter() = this is KtPropertyAccessor && isGetter

    fun KtDeclarationWithReturnType.hasDeclaredReturnType() = when (this) {
        is KtNamedFunction -> typeReference != null
        is KtProperty -> typeReference != null || getter?.typeReference != null
        is KtPropertyAccessor -> typeReference != null || property.typeReference != null
        else -> false
    }

    fun KtDeclarationWithReturnType.isEmptyFunction() =
        this is KtNamedFunction && hasBlockBody() && bodyBlockExpression?.statements?.isEmpty() == true

    if (this !is KtNamedFunction && this !is KtProperty && !isPropertyGetter()) return null
    if (hasDeclaredReturnType()) return null
    if (isEmptyFunction()) return analysisSession.builtinTypes.unit
    return null
}
