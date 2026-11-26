import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
    Reports truth-table-like Kotlin samples for the Boolean infix functions
    <code>and</code>, <code>or</code>, and <code>xor</code> when their direct
    assertions do not cover all four literal operand combinations in the
    canonical order: false/false, false/true, true/false, true/true.
    </body>
    </html>
""".trimIndent()

data class BooleanCase(
    val expression: KtBinaryExpression,
    val left: Boolean,
    val right: Boolean,
)

fun booleanLiteral(expression: org.jetbrains.kotlin.psi.KtExpression?): Boolean? {
    val constant = expression as? KtConstantExpression ?: return null
    return when (constant.text) {
        "true" -> true
        "false" -> false
        else -> null
    }
}

fun assertionCall(statement: org.jetbrains.kotlin.psi.KtExpression): KtCallExpression? {
    val call = when (statement) {
        is KtCallExpression -> statement
        is KtDotQualifiedExpression -> statement.selectorExpression as? KtCallExpression
        else -> null
    } ?: return null

    val callee = call.calleeExpression as? KtNameReferenceExpression ?: return null
    val target = callee.reference?.resolve() as? KtNamedFunction ?: return null
    if (target.name !in setOf("assertTrue", "assertFalse")) return null
    if (target.containingKtFile.packageFqName.asString() != "kotlin.test") return null
    return call
}

val incompleteBooleanTruthTableInspection = localInspection { psiFile, inspection ->
    if (psiFile !is KtFile) return@localInspection

    val canonicalOrder = listOf(
        false to false,
        false to true,
        true to false,
        true to true,
    )

    psiFile.descendantsOfType<KtNamedFunction>().forEach { function ->
        val body = function.bodyExpression as? KtBlockExpression ?: return@forEach
        val casesByOperator = linkedMapOf<String, MutableList<BooleanCase>>()

        body.statements.forEach { statement ->
            val call = assertionCall(statement) ?: return@forEach

            val binary = call.valueArguments.firstOrNull()?.getArgumentExpression() as? KtBinaryExpression
                ?: return@forEach
            val operator = binary.operationReference.getReferencedName()
            if (operator !in setOf("and", "or", "xor")) return@forEach
            if (binary.operationReference.reference?.resolve() == null) return@forEach

            val left = booleanLiteral(binary.left) ?: return@forEach
            val right = booleanLiteral(binary.right) ?: return@forEach
            casesByOperator.getOrPut(operator) { mutableListOf() }
                .add(BooleanCase(binary, left, right))
        }

        casesByOperator.forEach { (operator, cases) ->
            if (cases.size < 3) return@forEach
            val actualOrder = cases.map { it.left to it.right }
            if (actualOrder == canonicalOrder) return@forEach

            cases.forEach { case ->
                inspection.registerProblem(
                    case.expression,
                    "Boolean '$operator' sample should cover all four literal operand combinations in canonical truth-table order",
                )
            }
        }
    }
}

listOf(
    InspectionKts(
        id = "boolean-operator-sample-incomplete-truth-table",
        localTool = incompleteBooleanTruthTableInspection,
        name = "Boolean operator sample has an incomplete or unordered truth table",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
