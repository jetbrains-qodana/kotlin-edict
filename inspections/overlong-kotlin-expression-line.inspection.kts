import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiComment
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBlockStringTemplateEntry
import org.jetbrains.kotlin.psi.KtCallElement
import org.jetbrains.kotlin.psi.KtDestructuringDeclaration
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtImportDirective
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtOperationReferenceExpression
import org.jetbrains.kotlin.psi.KtPackageDirective
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtStringTemplateEntry
import org.jetbrains.kotlin.psi.KtValueArgumentList
import org.jetbrains.kotlin.psi.KtWhenEntry

val rightMargin = 140
val continuationIndent = 4

class SourceLine(val start: Int, val end: Int, val indentation: Int) {
    var codeEnd: Int = start
    var pendingAnchor: PsiElement? = null
    var anchor: PsiElement? = null
    var splitOffset: Int = start
}

fun longLines(text: CharSequence, margin: Int): List<SourceLine> = buildList {
    var start = 0
    while (start < text.length) {
        ProgressManager.checkCanceled()
        val newline = text.indexOf('\n', start).let { if (it < 0) text.length else it }
        val end = if (newline > start && text[newline - 1] == '\r') newline - 1 else newline
        if (end - start > margin) {
            var firstContent = start
            while (firstContent < end && text[firstContent].isWhitespace()) firstContent++
            if (firstContent < end) add(SourceLine(start, end, firstContent - start))
        }
        start = newline + 1
    }
}

fun nextAfterSubtree(element: PsiElement, root: PsiElement): PsiElement? {
    var current: PsiElement? = element
    while (current != null && current != root) {
        current.nextSibling?.let { return it }
        current = current.parent
    }
    return null
}

fun allowsBreakAfter(element: PsiElement): Boolean {
    val parent = element.parent
    return when (element.node.elementType) {
        KtTokens.EQ -> when (parent) {
            is KtProperty -> parent.initializer != null
            is KtDestructuringDeclaration -> parent.initializer != null
            is KtNamedFunction -> !parent.hasBlockBody() && parent.bodyExpression != null
            is KtOperationReferenceExpression -> (parent.parent as? KtBinaryExpression)?.right != null
            else -> false
        }
        KtTokens.ARROW -> parent is KtWhenEntry && parent.expression != null
        KtTokens.RPAR -> parent is KtIfExpression && parent.then != null
        KtTokens.ELSE_KEYWORD -> parent is KtIfExpression && parent.`else` != null
        KtTokens.LPAR, KtTokens.COMMA -> parent is KtValueArgumentList && parent.parent is KtCallElement
        else -> false
    }
}

fun allowsBreakBefore(element: PsiElement): Boolean = when (element.node.elementType) {
    KtTokens.DOT, KtTokens.SAFE_ACCESS -> (element.parent as? KtQualifiedExpression)?.selectorExpression != null
    KtTokens.ELVIS -> ((element.parent as? KtOperationReferenceExpression)?.parent as? KtBinaryExpression)?.right != null
    else -> false
}

val overlongExpressionLine = localInspection { psiFile, inspection ->
    val kotlinFile = psiFile as? KtFile ?: return@localInspection
    val lines = longLines(kotlinFile.viewProvider.contents, rightMargin)
    if (lines.isEmpty()) return@localInspection

    var lineIndex = 0
    var offset = 0
    var current: PsiElement? = kotlinFile.firstChild
    while (current != null && lineIndex < lines.size) {
        ProgressManager.checkCanceled()
        val element = current
        val isTrivia = element is PsiWhiteSpace || element is PsiComment
        val isOpaque = element is KtImportDirective || element is KtPackageDirective ||
                element is KtStringTemplateEntry && element !is KtBlockStringTemplateEntry
        val firstChild = if (isTrivia || isOpaque) null else element.firstChild
        if (firstChild != null) {
            current = firstChild
            continue
        }

        val start = offset
        offset += element.textLength
        while (lineIndex < lines.size && lines[lineIndex].end <= start) lineIndex++
        val line = lines.getOrNull(lineIndex) ?: break
        if (!isTrivia && offset > start && start >= line.start) {
            if (line.codeEnd > line.start && start - line.start <= rightMargin) {
                val type = element.node.elementType
                val anchor = if (allowsBreakBefore(element)) element else line.pendingAnchor?.takeUnless {
                    type == KtTokens.RPAR || type == KtTokens.LBRACE || type == KtTokens.RBRACE || type == KtTokens.COMMA
                }
                if (anchor != null) {
                    line.anchor = anchor
                    line.splitOffset = start
                }
            }
            line.pendingAnchor = if (allowsBreakAfter(element)) element else null
            line.codeEnd = minOf(offset, line.end)
        }
        current = nextAfterSubtree(element, kotlinFile)
    }

    for (line in lines) {
        ProgressManager.checkCanceled()
        val anchor = line.anchor ?: continue
        if (line.codeEnd - line.start > rightMargin &&
            line.codeEnd - line.splitOffset + line.indentation + continuationIndent <= rightMargin
        ) {
            inspection.registerProblem(anchor, "Wrap this expression to fit the $rightMargin-character line margin")
        }
    }
}

listOf(
    InspectionKts(
        id = "overlong-kotlin-expression-line",
        name = "Overlong Kotlin expression line",
        htmlDescription = """
            <html><body><p>Reports Kotlin expression code beyond the $rightMargin-character
            line margin when an inline initializer, assignment, branch, argument, qualified access,
            or Elvis expression provides a continuation point that can bring the code within the margin.</p>
            <p>Wrap the expression at the highlighted continuation point.</p></body></html>
        """.trimIndent(),
        localTool = overlongExpressionLine,
        language = "kotlin",
    ),
)
