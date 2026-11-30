package org.jetbrains.kotlin.fir.analysis

import com.intellij.psi.util.elementType
import org.jetbrains.kotlin.KtLightSourceElement
import org.jetbrains.kotlin.KtPsiSourceElement
import org.jetbrains.kotlin.KtSourceElement
import org.jetbrains.kotlin.toKtLightSourceElement
import org.jetbrains.kotlin.toKtPsiSourceElement
import org.jetbrains.kotlin.psi.KtImplementationDetail
import org.jetbrains.kotlin.psi.psiUtil.allChildren
import org.jetbrains.kotlin.syntax.BasicSyntaxElementTypeIds
import org.jetbrains.kotlin.syntax.SyntaxId
import org.jetbrains.kotlin.syntax.SyntaxIdSet
import org.jetbrains.kotlin.syntax.syntaxId
import org.jetbrains.kotlin.util.getChildren
import org.jetbrains.kotlin.utils.addToStdlib.butIf
import org.jetbrains.kotlin.utils.addToStdlib.popLast

@OptIn(KtImplementationDetail::class)
@PublishedApi
internal inline fun KtSourceElement.forEachChildMatching(
    depth: Int,
    reverse: Boolean,
    isTargetType: (SyntaxId) -> Boolean,
    processChild: (KtSourceElement) -> Unit,
) {
    when (this) {
        is KtPsiSourceElement -> {
            forEachChildOfType(
                psi, depth, reverse, isTargetType,
                getElementType = { it.elementType?.syntaxId() ?: BasicSyntaxElementTypeIds.NO_ID },
                getChildren = { it.allChildren.toList() },
            ) {
                processChild(it.toKtPsiSourceElement())
            }
        }
        is KtLightSourceElement -> {
            forEachChildOfType(
                lighterASTNode, depth, reverse, isTargetType,
                getElementType = { it.tokenType.syntaxId() },
                getChildren = { it.getChildren(treeStructure) },
            ) {
                processChild(it.toKtLightSourceElement(treeStructure))
            }
        }
    }
}

inline fun KtSourceElement.forEachChildOfType(
    types: SyntaxIdSet,
    depth: Int,
    reverse: Boolean = false,
    processChild: (KtSourceElement) -> Unit,
) {
    forEachChildMatching(depth, reverse, isTargetType = { it in types }, processChild)
}

inline fun <T> forEachChildOfType(
    root: T,
    depth: Int,
    reverse: Boolean = false,
    isTargetType: (SyntaxId) -> Boolean,
    getElementType: (T) -> SyntaxId,
    getChildren: (T) -> List<T>,
    processChild: (T) -> Unit,
) {
    val stack = mutableListOf(root to 0)
    while (stack.isNotEmpty()) {
        val (element, currentDepth) = stack.popLast()
        if (currentDepth != 0 && isTargetType(getElementType(element))) {
            processChild(element)
        }
        if (currentDepth == depth) continue
        getChildren(element).butIf(!reverse) { it.asReversed() }.forEach { child ->
            stack += child to (currentDepth + 1)
        }
    }
}
