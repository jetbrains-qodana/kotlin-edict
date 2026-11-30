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
     * Creates a string template with the given [content] whose interpolation prefix is [prefixLength] dollar signs. A raw (triple-quoted)
     * template is used when [content] spans multiple lines or [forceMultiQuoted] is `true`, and a regular (double-quoted) one otherwise.
     *
     * @throws IllegalStateException if [prefixLength] is not positive
     */
    fun createMultiDollarStringTemplate(
        @NonNls content: String,
        prefixLength: Int,
        forceMultiQuoted: Boolean = false,
    ): KtStringTemplateExpression {
        checkInterpolationPrefixLength(prefixLength)
        val quote = if (content.lines().size > 1 || forceMultiQuoted) "\"\"\"" else "\""
        val prefix = "$".repeat(prefixLength)
        return createExpression("$prefix$quote$content$quote") as KtStringTemplateExpression
    }

    private fun checkInterpolationPrefixLength(prefixLength: Int) {
        check(prefixLength > 0) { "Interpolation prefix length should be more than 0, got $prefixLength" }
    }

    fun createExpression(@NonNls text: String): KtExpression = TODO()
}
