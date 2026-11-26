import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtThrowExpression

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
    Reports a direct throw of the base <code>AssertionError</code>. A dedicated subtype lets callers
    distinguish a domain-specific assertion failure by type instead of depending on its message.
    </body>
    </html>
""".trimIndent()

val directGenericAssertionErrorInspection = localInspection { psiFile, inspection ->
    if (psiFile !is KtFile) return@localInspection

    psiFile.descendantsOfType<KtThrowExpression>().forEach { throwExpression ->
        val thrownExpression = throwExpression.thrownExpression ?: return@forEach
        val isDirectCall = thrownExpression is KtCallExpression ||
            (thrownExpression is KtQualifiedExpression && thrownExpression.selectorExpression is KtCallExpression)
        if (!isDirectCall) return@forEach

        val thrownTypeFqn = analyze(thrownExpression) {
            thrownExpression.expressionType?.expandedSymbol?.getFQN()
        } ?: return@forEach

        if (thrownTypeFqn != "java.lang.AssertionError" && thrownTypeFqn != "kotlin.AssertionError") return@forEach

        inspection.registerProblem(
            throwExpression,
            "Throw a dedicated AssertionError subtype so callers can distinguish this failure without inspecting its message",
        )
    }
}

listOf(
    InspectionKts(
        id = "direct-generic-assertion-error",
        localTool = directGenericAssertionErrorInspection,
        name = "Direct throw of generic AssertionError",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)