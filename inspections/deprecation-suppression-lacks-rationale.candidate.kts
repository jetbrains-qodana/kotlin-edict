import com.intellij.psi.PsiComment
import org.intellij.lang.annotations.Language as HtmlLanguage
import org.jetbrains.kotlin.psi.KtAnnotatedExpression
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtLiteralStringTemplateEntry
import org.jetbrains.kotlin.psi.KtModifierList
import org.jetbrains.kotlin.psi.KtStringTemplateExpression

@HtmlLanguage("HTML")
val htmlDescription = """
    <html>
    <body>
    Reports Kotlin <code>@Suppress</code> annotations for deprecation diagnostics when the
    suppressed element contains no explanatory comment. A rationale documents why deprecated
    code must remain, or makes an obsolete suppression easier to recognize and remove.
    </body>
    </html>
""".trimIndent()

val deprecationSuppressionLacksRationale = localInspection { psiFile, inspection ->
    val ktFile = psiFile as? KtFile ?: return@localInspection
    val scopesWithComments = mutableSetOf<com.intellij.psi.PsiElement>()
    ktFile.descendantsOfType<PsiComment>().forEach { comment ->
        comment.parents(withSelf = false)
            .takeWhile { it != ktFile.parent }
            .forEach(scopesWithComments::add)
    }

    ktFile.descendantsOfType<KtAnnotationEntry>().forEach { annotation ->
        if (annotation.shortName?.asString() != "Suppress") return@forEach

        val suppressesDeprecation = annotation.valueArguments.any { argument ->
            val expression = argument.getArgumentExpression() as? KtStringTemplateExpression
                ?: return@any false
            expression.entries.isNotEmpty() &&
                expression.entries.all { it is KtLiteralStringTemplateEntry } &&
                expression.text.removeSurrounding("\"").contains("DEPRECATION", ignoreCase = true)
        }
        if (!suppressesDeprecation) return@forEach

        val annotatedScope = when (val parent = annotation.parent) {
            is KtAnnotatedExpression -> parent
            is KtModifierList -> parent.parent
            else -> parent
        }
        val hasRationale = annotatedScope in scopesWithComments
        if (!hasRationale) {
            inspection.registerProblem(
                annotation,
                "Explain why this deprecation suppression is needed, or remove it if it is obsolete",
            )
        }
    }
}

listOf(
    InspectionKts(
        id = "deprecation-suppression-lacks-rationale",
        localTool = deprecationSuppressionLacksRationale,
        name = "Deprecation suppression lacks a rationale",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    ),
)
