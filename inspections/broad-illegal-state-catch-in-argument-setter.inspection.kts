import org.intellij.lang.annotations.Language
import com.intellij.psi.PsiElement
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtTryExpression

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
    Reports catches of <code>IllegalStateException</code> whose protected region performs
    multiple calls. Such a handler cannot distinguish the state failure it intends to
    recover from from an <code>IllegalStateException</code> thrown by another call, and may
    accidentally hide conversion, validation, or setter failures.
    </body>
    </html>
""".trimIndent()

val broadIllegalStateCatchInspection = localInspection { psiFile, inspection ->
    val kotlinFile = psiFile as? KtFile ?: return@localInspection

    fun visitAndCountCalls(element: PsiElement): Int {
        if (element is KtTryExpression) {
            val callsInProtectedRegion = visitAndCountCalls(element.tryBlock)
            if (callsInProtectedRegion >= 2) {
                element.catchClauses.forEach { catchClause ->
                    val exceptionType = catchClause.catchParameter?.typeReference ?: return@forEach
                    val exceptionFqn = analyze(exceptionType) {
                        exceptionType.type.expandedSymbol?.getFQN()
                    } ?: return@forEach
                    if (exceptionFqn != "java.lang.IllegalStateException" &&
                        exceptionFqn != "kotlin.IllegalStateException"
                    ) return@forEach

                    inspection.registerProblem(
                        exceptionType,
                        "This IllegalStateException catch covers multiple calls and cannot distinguish which call failed"
                    )
                }
            }

            var callsInWholeExpression = callsInProtectedRegion
            element.children.forEach { child ->
                if (child !== element.tryBlock) {
                    callsInWholeExpression = minOf(2, callsInWholeExpression + visitAndCountCalls(child))
                }
            }
            return callsInWholeExpression
        }

        if (element is KtNamedFunction) {
            element.children.forEach(::visitAndCountCalls)
            return 0
        }

        var callCount = if (element is KtCallExpression) 1 else 0
        element.children.forEach { child ->
            callCount = minOf(2, callCount + visitAndCountCalls(child))
        }
        return callCount
    }

    visitAndCountCalls(kotlinFile)
}

listOf(
    InspectionKts(
        id = "broad-illegal-state-catch-in-argument-setter",
        localTool = broadIllegalStateCatchInspection,
        name = "IllegalStateException catch covers multiple calls",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
