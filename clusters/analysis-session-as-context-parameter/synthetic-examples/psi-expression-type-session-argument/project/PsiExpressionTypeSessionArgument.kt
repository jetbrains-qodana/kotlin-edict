package org.jetbrains.kotlin.analysis.api.fir.utils

import org.jetbrains.kotlin.analysis.api.fir.KaFirSession
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.fir.builder.parseCharacter
import org.jetbrains.kotlin.name.StandardClassIds
import org.jetbrains.kotlin.psi.*
import org.jetbrains.kotlin.psi.psiUtil.inferClassIdByPsi
import org.jetbrains.kotlin.psi.psiUtil.unwrapParenthesesLabelsAndAnnotations

internal fun KtExpression.getExpressionTypeByPsiOrNull(analysisSession: KaFirSession, noExpectedType: Boolean): KaType? {
    val unwrappedExpression = unwrapParenthesesLabelsAndAnnotations()
    return with(analysisSession.builtinTypes) {
        when (unwrappedExpression) {
            is KtStringTemplateExpression -> string

            is KtConstantExpression -> {
                val classId = unwrappedExpression.inferClassIdByPsi()
                if (classId == StandardClassIds.Char && unwrappedExpression.text.parseCharacter().value == null) return null

                val dependsOnExpectedType = when (classId) {
                    StandardClassIds.Int, StandardClassIds.UInt -> true
                    else -> false
                }
                if (dependsOnExpectedType && !noExpectedType) return null
                when (classId) {
                    StandardClassIds.Int -> int
                    StandardClassIds.Long -> long
                    StandardClassIds.Float -> float
                    StandardClassIds.Double -> double
                    StandardClassIds.Char -> char
                    StandardClassIds.Boolean -> boolean
                    StandardClassIds.UInt, StandardClassIds.ULong -> analysisSession.buildClassType(classId)
                    else -> null
                }
            }

            else -> null
        }
    }
}
