import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtForExpression
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtPrefixExpression
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtReturnExpression

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
    Reports a mutable Boolean initialized to <code>false</code>, set to <code>true</code> by the
    sole statement of a <code>for</code> loop, and returned immediately afterwards. Such an
    accumulating search flag can be expressed directly with <code>any</code>, avoiding a mutable
    variable and making the search intent explicit. A leading <code>!flag</code> guard is allowed.
    Loops that perform another action, reset the flag, or invoke an unqualified condition helper
    whose repeated effects may be required are not reported.
    </body>
    </html>
""".trimIndent()

fun KtExpression.singleExpression(): KtExpression? =
    if (this is KtBlockExpression) statements.singleOrNull() else this

fun KtExpression.isTrueAssignmentTo(property: KtProperty): Boolean {
    val assignment = singleExpression() as? KtBinaryExpression ?: return false
    if (assignment.operationToken != KtTokens.EQ) return false
    val left = assignment.left as? KtNameReferenceExpression ?: return false
    if (left.reference?.resolve() != property) return false
    val right = assignment.right as? KtConstantExpression ?: return false
    return right.text == "true"
}

fun KtExpression.isNegatedReferenceTo(property: KtProperty): Boolean {
    val negation = this as? KtPrefixExpression ?: return false
    if (negation.operationToken != KtTokens.EXCL) return false
    val reference = negation.baseExpression as? KtNameReferenceExpression ?: return false
    return reference.reference?.resolve() == property
}

fun KtExpression.isLeadingFlagGuard(property: KtProperty): Boolean {
    val conjunction = this as? KtBinaryExpression ?: return false
    if (conjunction.operationToken != KtTokens.ANDAND) return false
    val left = conjunction.left ?: return false
    val right = conjunction.right ?: return false
    if (!left.isNegatedReferenceTo(property)) return false
    return right.descendantsOfType<KtNameReferenceExpression>()
        .none { it.reference?.resolve() == property }
}

fun KtCallExpression.hasExplicitReceiver(): Boolean {
    val qualifiedParent = parent as? KtQualifiedExpression ?: return false
    return qualifiedParent.selectorExpression == this
}

fun KtExpression.containsUnqualifiedCall(): Boolean {
    val directCall = this as? KtCallExpression
    if (directCall != null && !directCall.hasExplicitReceiver()) return true
    return descendantsOfType<KtCallExpression>().any { !it.hasExplicitReceiver() }
}

val booleanAccumulationLoopInspection = localInspection { psiFile, inspection ->
    val ktFile = psiFile as? KtFile ?: return@localInspection

    ktFile.descendantsOfType<KtBlockExpression>().forEach { block ->
        val statements = block.statements
        for (index in 0..statements.size - 3) {
            val property = statements[index] as? KtProperty ?: continue
            if (!property.isVar || property.initializer?.text != "false") continue

            val loop = statements[index + 1] as? KtForExpression ?: continue
            val returned = statements[index + 2] as? KtReturnExpression ?: continue
            val returnedReference = returned.returnedExpression as? KtNameReferenceExpression ?: continue
            if (returnedReference.reference?.resolve() != property) continue

            val onlyLoopStatement = loop.body?.singleExpression() as? KtIfExpression ?: continue
            if (onlyLoopStatement.`else` != null) continue
            val thenBranch = onlyLoopStatement.then ?: continue
            if (!thenBranch.isTrueAssignmentTo(property)) continue

            val condition = onlyLoopStatement.condition ?: continue
            val conditionUsesFlag = condition.descendantsOfType<KtNameReferenceExpression>()
                .any { it.reference?.resolve() == property }
            if (conditionUsesFlag && !condition.isLeadingFlagGuard(property)) continue
            if (condition.containsUnqualifiedCall()) continue

            inspection.registerProblem(
                loop,
                "This loop only accumulates whether an element matches; express the search with any"
            )
        }
    }
}

listOf(
    InspectionKts(
        id = "boolean-accumulation-loop-can-use-any",
        localTool = booleanAccumulationLoopInspection,
        name = "Boolean accumulation loop can use any",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
