package org.jetbrains.kotlin.psi.psiUtil

import com.intellij.psi.PsiComment
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.lexer.KtTokens.PLUS
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtImplementationDetail
import org.jetbrains.kotlin.psi.KtOperationReferenceExpression
import org.jetbrains.kotlin.psi.KtStringTemplateExpression

/**
 * Emulates recursion with an explicit stack to avoid stack overflows on large string-concatenation expressions such as `val x = "a0" + "a1"
 * + ... + "a9999"` (relatively common in machine-generated code).
 *
 * This method traverses this expression and tries to extract all string-template nodes. It returns the nested expressions in source order
 * if this [KtBinaryExpression] matches the string-literal concatenation pattern; otherwise, it returns `null`. Nested expressions are
 * processed iteratively by pushing nodes onto an input stack.
 *
 * For example, `"a" + "b" + "c"` is represented as:
 *
 * ```
 *          '+'(0)
 *      '+'(1)     'c'
 *  'a'        'b'
 * ```
 * The method returns `'a', 'b', 'c'` when [fullFidelity] is `false`. When [fullFidelity] is `true`, it returns `'a', 'b', '+'(1), 'c',
 * '+'(0)` plus hidden tokens between them (whitespace or comments). Use the full-fidelity mode when callers need the complete tree structure.
 *
 * [fullFidelity] also dictates how the tree is traversed. The full-fidelity mode has to walk the AST children as it reports
 * whitespaces and comments as well. Otherwise, only the operands matter, so they are requested via [KtBinaryExpression.getLeft] and
 * [KtBinaryExpression.getRight], which are able to answer from the stub tree. This way a stub-based string concatenation
 * (an annotation argument, in practice) doesn't have to load the AST at all.
 *
 * The only behavioral difference between the two modes is a `KtBinaryExpression` which has both operands **and** an unexpected child
 * such as a [PsiErrorElement]: the full-fidelity mode bails out, while the operand-based one folds the concatenation.
 */
@KtImplementationDetail
private fun KtBinaryExpression.tryFlattenStringConcatenation(fullFidelity: Boolean): List<PsiElement>? {
    if (operationToken != PLUS) return null

    val input = mutableListOf<PsiElement>().also { it.add(this) }
    val output = ArrayDeque<PsiElement>()

    while (true) {
        when (val node = input.removeLastOrNull() ?: break) {
            is KtBinaryExpression -> {
                if (fullFidelity) {
                    var child = node.firstChild
                    while (child != null) {
                        input.add(child)
                        child = child.nextSibling
                    }
                } else {
                    if (node.operationTokenOrNull != PLUS) {
                        return null
                    }
                    input.add(node.left ?: return null)
                    input.add(node.right ?: return null)
                }
            }
            is KtStringTemplateExpression -> {
                output.addFirst(node)
            }
            is PsiWhiteSpace,
            is PsiComment
                -> {
                if (fullFidelity) {
                    output.addFirst(node)
                }
            }
            is KtOperationReferenceExpression -> {
                if (node.operationSignTokenType != PLUS) {
                    return null
                }
                if (fullFidelity) {
                    output.addFirst(node)
                }
            }
            else -> {
                return null
            }
        }
    }

    return output
}
