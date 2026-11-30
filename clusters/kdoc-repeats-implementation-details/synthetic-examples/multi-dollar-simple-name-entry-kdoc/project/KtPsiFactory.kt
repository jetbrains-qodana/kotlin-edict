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
    @JvmOverloads
    constructor(project: Project, markGenerated: Boolean = true) :
            this(project, markGenerated, context = null, eventSystemEnabled = false)

    /**
     * Creates a simple-name string-template entry (`$name`) for the given [name], for a string template whose interpolation prefix is
     * [prefixLength] dollar signs (for example, `$$name` when [prefixLength] is `2`).
     *
     * @throws IllegalStateException if [prefixLength] is not positive
     */
    fun createMultiDollarSimpleNameStringTemplateEntry(@NonNls name: String, prefixLength: Int): KtSimpleNameStringTemplateEntry {
        checkInterpolationPrefixLength(prefixLength)
        val prefix = "$".repeat(prefixLength)
        return createMultiDollarStringTemplate("$prefix$name", prefixLength).entries[0] as KtSimpleNameStringTemplateEntry
    }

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

    fun createExpression(@NonNls text: String): KtExpression {
        val expression = createProperty("val x =\n$text").initializer ?: error("Failed to create expression from text: '$text'")
        assert(expression.text == text) {
            "Failed to create expression from text: '$text', resulting expression's text was: '${expression.text}'"
        }
        return expression
    }

    fun createProperty(@NonNls text: String): KtProperty = TODO()
}

interface KtExpression {
    val text: String
}

class KtProperty(val initializer: KtExpression?)

open class KtStringTemplateExpression(override val text: String, val entries: Array<KtStringTemplateEntry>) : KtExpression
abstract class KtStringTemplateEntry
abstract class KtStringTemplateEntryWithExpression : KtStringTemplateEntry()
open class KtSimpleNameStringTemplateEntry : KtStringTemplateEntryWithExpression()
