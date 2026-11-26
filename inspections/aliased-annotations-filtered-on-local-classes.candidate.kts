import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBinaryExpressionWithTypeRHS
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import com.intellij.psi.util.PsiTreeUtil

val htmlDescription = """
    <html>
    <body>
    Reports annotation pipelines that unconditionally discard resolved annotations whose type has an abbreviation.
    Such filtering must be conditional because local classes are matched from resolved annotations and therefore need
    annotations written through type aliases to remain eligible.
    </body>
    </html>
""".trimIndent()

fun KtLambdaExpression.isCurrentElementReference(reference: KtNameReferenceExpression): Boolean {
    val parameters = functionLiteral.valueParameters
    return if (parameters.isEmpty()) {
        reference.getReferencedName() == "it"
    } else {
        reference.reference?.resolve() in parameters
    }
}

fun KtLambdaExpression.isDirectPropertyPathFromCurrentElement(expression: KtExpression): Boolean = when (expression) {
    is KtNameReferenceExpression -> isCurrentElementReference(expression)
    is KtParenthesizedExpression -> expression.expression?.let { isDirectPropertyPathFromCurrentElement(it) } == true
    is KtBinaryExpressionWithTypeRHS -> expression.left?.let { isDirectPropertyPathFromCurrentElement(it) } == true
    is KtQualifiedExpression -> {
        val selector = expression.selectorExpression as? KtNameReferenceExpression
        selector?.reference?.resolve() != null && isDirectPropertyPathFromCurrentElement(expression.receiverExpression)
    }
    else -> false
}

fun KtExpression.isFromAnnotationsProperty(): Boolean {
    var current: KtExpression = this
    while (current is KtQualifiedExpression) {
        val selector = current.selectorExpression
        if (selector is KtNameReferenceExpression &&
            selector.getReferencedName() == "annotations" &&
            selector.reference?.resolve() != null
        ) {
            return true
        }
        current = current.receiverExpression
    }
    return current is KtNameReferenceExpression &&
        current.getReferencedName() == "annotations" &&
        current.reference?.resolve() != null
}

fun KtExpression.isLiteralTrue(): Boolean = when (this) {
    is KtConstantExpression -> text == "true"
    is KtParenthesizedExpression -> expression?.isLiteralTrue() == true
    else -> false
}

fun KtIfExpression.hasTrueAlternativeTo(expression: KtExpression): Boolean {
    val thenBranch = then
    val elseBranch = `else`
    return when {
        thenBranch != null && PsiTreeUtil.isAncestor(thenBranch, expression, false) ->
            elseBranch?.isLiteralTrue() == true
        elseBranch != null && PsiTreeUtil.isAncestor(elseBranch, expression, false) ->
            thenBranch?.isLiteralTrue() == true
        else -> false
    }
}

val aliasedAnnotationsFilteredOnLocalClasses = localInspection { psiFile, inspection ->
    psiFile.descendantsOfType<KtNameReferenceExpression>().forEach { abbreviationReference ->
        if (abbreviationReference.getReferencedName() != "abbreviatedType" ||
            abbreviationReference.reference?.resolve() == null
        ) return@forEach

        val abbreviationAccess = abbreviationReference.parent as? KtQualifiedExpression ?: return@forEach
        if (abbreviationAccess.selectorExpression != abbreviationReference) return@forEach

        val lambda = abbreviationReference.parents(withSelf = false)
            .filterIsInstance<KtLambdaExpression>()
            .firstOrNull()
            ?: return@forEach
        if (!lambda.isDirectPropertyPathFromCurrentElement(abbreviationAccess.receiverExpression)) return@forEach

        val call = lambda.parent?.parent as? org.jetbrains.kotlin.psi.KtCallExpression ?: return@forEach
        val callee = call.calleeExpression as? KtNameReferenceExpression ?: return@forEach
        val filteringOperation = callee.getReferencedName()
        if (filteringOperation !in setOf("filter", "filterNot") || callee.reference?.resolve() == null) return@forEach

        val qualifiedCall = call.parent as? KtQualifiedExpression ?: return@forEach
        if (qualifiedCall.selectorExpression != call || !qualifiedCall.receiverExpression.isFromAnnotationsProperty()) {
            return@forEach
        }

        val nullCheck = abbreviationReference.parents(withSelf = false)
            .takeWhile { it != lambda }
            .filterIsInstance<KtBinaryExpression>()
            .firstOrNull { expression ->
                val expectedOperation = if (filteringOperation == "filter") KtTokens.EQEQ else KtTokens.EXCLEQ
                expression.operationToken == expectedOperation &&
                    (expression.left?.text == "null" || expression.right?.text == "null")
            }
            ?: return@forEach

        val enclosingPredicateElements = nullCheck.parents(withSelf = false).takeWhile { it != lambda }.toList()
        val guardedByAlternative = enclosingPredicateElements
            .filterIsInstance<KtBinaryExpression>()
            .any { it.operationToken == KtTokens.OROR } ||
            enclosingPredicateElements
                .filterIsInstance<KtIfExpression>()
                .any { it.hasTrueAlternativeTo(nullCheck) }
        if (guardedByAlternative) return@forEach

        inspection.registerProblem(
            nullCheck,
            "This annotation abbreviation filter is unconditional; preserve aliased annotations for local classes",
        )
    }
}

listOf(
    InspectionKts(
        id = "aliased-annotations-filtered-on-local-classes",
        localTool = aliasedAnnotationsFilteredOnLocalClasses,
        name = "Aliased annotations filtered on local classes",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
