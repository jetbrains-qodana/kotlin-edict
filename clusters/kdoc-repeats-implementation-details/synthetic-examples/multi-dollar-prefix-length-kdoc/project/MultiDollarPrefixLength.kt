package org.jetbrains.kotlin.psi

import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Key
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFileFactory
import com.intellij.util.LocalTimeCounter
import org.jetbrains.annotations.NonNls
import org.jetbrains.kotlin.idea.KotlinFileType
import org.jetbrains.kotlin.utils.checkWithAttachment

private const val DO_NOT_ANALYZE_NOTIFICATION = "This file was created by KtPsiFactory and should not be analyzed\n" +
        "Use createAnalyzableFile to create file that can be analyzed\n"

var KtFile.doNotAnalyze: String? by UserDataProperty(Key.create("DO_NOT_ANALYZE"))
var KtFile.analysisContext: PsiElement? by UserDataProperty(Key.create("ANALYSIS_CONTEXT"))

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
     * @param prefixLength interpolation prefix length
     * @param forceMultiQuoted if set to `true`, a triple-quoted string will be created even for single-line content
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

    private fun doCreateExpression(@NonNls text: String): KtExpression? {
        return createProperty("val x =\n$text").initializer
    }

    fun createExpression(@NonNls text: String): KtExpression {
        val expression = doCreateExpression(text) ?: error("Failed to create expression from text: '$text'")
        assert(expression.text == text) {
            "Failed to create expression from text: '$text', resulting expression's text was: '${expression.text}'"
        }
        return expression
    }

    fun createProperty(@NonNls text: String): KtProperty {
        return createDeclaration(text)
    }

    fun <TDeclaration : KtDeclaration> createDeclaration(@NonNls text: String): TDeclaration {
        val file = createFile(text)
        val declarations = file.declarations
        checkWithAttachment(declarations.size == 1, { "unexpected ${declarations.size} declarations" }) {
            it.withAttachment("text.kt", text)
            for (d in declarations.withIndex()) {
                it.withPsiAttachment("declaration${d.index}.kt", d.value)
            }
        }
        @Suppress("UNCHECKED_CAST")
        return declarations.first() as TDeclaration
    }

    fun createFile(@NonNls text: String): KtFile {
        return createFile("dummy.kt", text)
    }

    private fun doCreateFile(@NonNls fileName: String, @NonNls text: String): KtFile {
        return PsiFileFactory.getInstance(project).createFileFromText(
            fileName,
            KotlinFileType.INSTANCE,
            text,
            LocalTimeCounter.currentTime(),
            eventSystemEnabled,
            markGenerated
        ) as KtFile
    }

    fun createFile(@NonNls fileName: String, @NonNls text: String): KtFile {
        val file = doCreateFile(fileName, text)
        val analysisContext = this@KtPsiFactory.context
        if (analysisContext != null) {
            file.analysisContext = analysisContext
        } else {
            file.doNotAnalyze = DO_NOT_ANALYZE_NOTIFICATION
        }
        return file
    }
}
