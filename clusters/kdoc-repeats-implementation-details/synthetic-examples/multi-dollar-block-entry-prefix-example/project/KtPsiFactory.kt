package org.jetbrains.kotlin.psi

import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import org.jetbrains.annotations.NonNls

class KtPsiFactory private constructor(
    private val project: Project,
    private val markGenerated: Boolean,
    private val context: PsiElement?,
    private val eventSystemEnabled: Boolean,
) {
    /**
     * Creates a block string-template entry (`${...}`) wrapping the given [expression], for a string template whose interpolation prefix is
     * [prefixLength] dollar signs (for example, `$${...}` when [prefixLength] is `2`).
     *
     * @throws IllegalStateException if [prefixLength] is not positive
     */
    fun createMultiDollarBlockStringTemplateEntry(expression: KtExpression, prefixLength: Int): KtStringTemplateEntryWithExpression {
        checkInterpolationPrefixLength(prefixLength)
        val prefix = "$$".repeat(prefixLength)
        val stringTemplateExpression =
            createExpressionByPattern("$prefix\"$prefix{$0}\"", expression, reformat = false) as KtStringTemplateExpression
        return stringTemplateExpression.entries[0] as KtStringTemplateEntryWithExpression
    }

    private fun checkInterpolationPrefixLength(prefixLength: Int) {
        check(prefixLength > 0) { "Interpolation prefix length should be more than 0, got $prefixLength" }
    }

    fun createExpression(@NonNls text: String): KtExpression = TODO()
}
