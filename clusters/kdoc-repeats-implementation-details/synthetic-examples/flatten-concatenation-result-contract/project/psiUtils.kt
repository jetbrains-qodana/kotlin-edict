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
import kotlin.collections.ArrayDeque

/**
 * Returns all operands of this `+` (string concatenation) expression in source order, flattening operands that are themselves nested `+`
 * expressions, or `null` if this expression is not such a string-literal concatenation.
 *
 * When [fullFidelity] is `false`, only the string-template operands are returned. When it is `true`, the result also includes the `+`
 * operation references and the hidden tokens (whitespace and comments) between operands, so the complete tree structure can
 * be reconstructed.
 *
 * For example, `"a" + "b" + "c"` is represented as:
 *
 * ```
 *          '+'(0)
 *      '+'(1)     'c'
 *  'a'        'b'
 * ```
 * The method returns `'a', 'b', 'c'` when [fullFidelity] is `false`, and `'a', 'b', '+'(1), 'c', '+'(0)` plus the hidden tokens between
 * them when [fullFidelity] is `true`.
 *
 * [fullFidelity] also dictates how the tree is traversed. The full-fidelity mode has to walk the AST children as it reports
 * whitespaces and comments as well. Otherwise, only the operands matter, so they are requested via [KtBinaryExpression.getLeft] and
 * [KtBinaryExpression.getRight], which are able to answer from the stub tree. This way a stub-based string concatenation
 * (an annotation argument, in practice) doesn't have to load the AST at all.
 *
 * The only behavioral difference between the two modes is a `KtBinaryExpression` which has both operands **and** an unexpected child
 * such as a [PsiErrorElement]: the full-fidelity mode bails out, while the operand-based one folds the concatenation.
 *
 * Implementation note: recursion is emulated with an explicit stack to avoid stack overflows on large concatenations such as `val x = "a0"
 * + "a1" + ... + "a9999"` (relatively common in machine-generated code).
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
