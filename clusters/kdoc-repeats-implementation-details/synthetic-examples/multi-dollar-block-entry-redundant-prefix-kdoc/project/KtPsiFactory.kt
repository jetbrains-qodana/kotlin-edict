package org.jetbrains.kotlin.psi

import com.intellij.openapi.project.Project
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFileFactory
import com.intellij.util.LocalTimeCounter
import org.jetbrains.annotations.NonNls
import org.jetbrains.kotlin.idea.KotlinFileType

class KtPsiFactory private constructor(
    private val project: Project,
    private val markGenerated: Boolean,
    private val context: PsiElement?,
    private val eventSystemEnabled: Boolean,
) {
    @JvmOverloads
    constructor(project: Project, markGenerated: Boolean = true) :
            this(project, markGenerated, context = null, eventSystemEnabled = false)

    /**
     * @param expression expression in curly braces
     * @param prefixLength interpolation prefix length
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

    fun createExpression(@NonNls text: String): KtExpression {
        val expression = createProperty("val x =\n$text").initializer ?: error("Failed to create expression from text: '$text'")
        assert(expression.text == text) {
            "Failed to create expression from text: '$text', resulting expression's text was: '${expression.text}'"
        }
        return expression
    }

    fun createProperty(@NonNls text: String): KtProperty {
        val file = PsiFileFactory.getInstance(project).createFileFromText(
            "dummy.kt", KotlinFileType.INSTANCE, text, LocalTimeCounter.currentTime(), eventSystemEnabled, markGenerated,
        ) as KtFile
        return file.declarations.single() as KtProperty
    }
}

fun KtPsiFactory.createExpressionByPattern(
    @NonNls pattern: String,
    @NonNls vararg args: Any,
    reformat: Boolean = true,
): KtExpression = createByPattern(pattern, *args, reformat = reformat) { createExpression(it) }
