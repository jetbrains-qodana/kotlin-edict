import com.intellij.psi.PsiComment
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiNamedElement
import com.intellij.psi.PsiWhiteSpace
import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
        Reports comments placed between assertions that exercise the same Boolean operator with
        literal operands. A comment that introduces a Boolean truth table belongs before the
        assertion sequence so that it does not interrupt the table.
    </body>
    </html>
""".trimIndent()

fun previousNonWhitespace(element: PsiElement): PsiElement? {
    var sibling = element.prevSibling
    while (sibling is PsiWhiteSpace) {
        sibling = sibling.prevSibling
    }
    return sibling
}

fun firstNonCommentAfter(comment: PsiComment): PsiElement? {
    var sibling = comment.nextSibling
    while (sibling is PsiWhiteSpace || sibling is PsiComment) {
        sibling = sibling.nextSibling
    }
    return sibling
}

fun booleanOperationInSingleArgumentCall(statement: PsiElement): KtBinaryExpression? {
    val call = when (statement) {
        is KtCallExpression -> statement
        is KtDotQualifiedExpression -> statement.selectorExpression as? KtCallExpression
        else -> null
    } ?: return null

    val callee = call.calleeExpression ?: return null
    val resolvedCallee = callee.references
        .asSequence()
        .mapNotNull { it.resolve() as? PsiNamedElement }
        .firstOrNull()
        ?: return null
    if (resolvedCallee.name?.startsWith("assert") != true) return null

    val operation = call.valueArguments
        .asSequence()
        .mapNotNull { it.getArgumentExpression() as? KtBinaryExpression }
        .firstOrNull { candidate ->
            val left = candidate.left as? KtConstantExpression
            val right = candidate.right as? KtConstantExpression
            left?.text in setOf("true", "false") &&
                right?.text in setOf("true", "false") &&
                candidate.operationReference.text in setOf("and", "or", "xor", "&&", "||")
        }
        ?: return null
    val left = operation.left as? KtConstantExpression ?: return null
    val right = operation.right as? KtConstantExpression ?: return null
    if (left.text !in setOf("true", "false") || right.text !in setOf("true", "false")) return null
    if (operation.operationReference.text !in setOf("and", "or", "xor", "&&", "||")) return null
    return operation
}

val truthTableCommentInspection = localInspection { psiFile, inspection ->
    psiFile.descendantsOfType<PsiComment>().forEach { comment ->
        if (comment.parent !is KtBlockExpression) return@forEach

        val previous = previousNonWhitespace(comment) ?: return@forEach
        if (previous is PsiComment) return@forEach
        val following = firstNonCommentAfter(comment) ?: return@forEach

        val precedingOperation = booleanOperationInSingleArgumentCall(previous) ?: return@forEach
        val followingOperation = booleanOperationInSingleArgumentCall(following) ?: return@forEach
        if (precedingOperation.operationReference.text != followingOperation.operationReference.text) return@forEach

        inspection.registerProblem(
            comment,
            "Place the Boolean truth-table comment before the assertion sequence"
        )
    }
}

listOf(
    InspectionKts(
        id = "boolean-truth-table-comment-inside-assertions",
        localTool = truthTableCommentInspection,
        name = "Boolean truth-table comment interrupts assertions",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
