package org.jetbrains.kotlin.analysis.api.fir.utils

import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.name.StandardClassIds
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtLoopExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPropertyAccessor
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.psiUtil.inferClassIdByPsi
import org.jetbrains.kotlin.psi.psiUtil.unwrapParenthesesLabelsAndAnnotations

context(analysisSession: KaFirSession)
internal fun KtDeclaration.inferReturnTypeByPsi(): KaType? {
    val singleExpression = when (this) {
        is KtNamedFunction -> when {
            hasDeclaredReturnType() -> return null
            hasBlockBody() -> return analysisSession.builtinTypes.unit
            isAnonymous -> return null
            else -> bodyExpression
        }
        is KtProperty -> when {
            typeReference != null || getter?.typeReference != null -> return null
            else -> initializer ?: getter?.bodyExpression
        }
        is KtParameter -> return when (val accessor = ownerFunction) {
            is KtPropertyAccessor if typeReference == null -> accessor.property.inferReturnTypeByPsi()
            else -> null
        }
        else -> return null
    }

    if (singleExpression?.unwrapParenthesesLabelsAndAnnotations() is KtLoopExpression) return null
    return singleExpression?.getExpressionTypeByPsiOrNull(noExpectedType = true)
}

context(analysisSession: KaFirSession)
internal fun KtExpression.getExpressionTypeByPsiOrNull(noExpectedType: Boolean): KaType? {
    val unwrappedExpression = unwrapParenthesesLabelsAndAnnotations()
    return with(analysisSession.builtinTypes) {
        when (unwrappedExpression) {
            is KtStringTemplateExpression -> string
            is KtLoopExpression -> unit
            is KtConstantExpression -> when (unwrappedExpression.inferClassIdByPsi()) {
                StandardClassIds.Int -> int.takeIf { noExpectedType }
                else -> null
            }
            else -> null
        }
    }
}