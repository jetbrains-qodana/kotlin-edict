package org.jetbrains.kotlin.fir.syntax

import org.jetbrains.kotlin.KtLightSourceElement
import org.jetbrains.kotlin.KtSourceElement
import org.jetbrains.kotlin.fir.FirSessionComponent
import org.jetbrains.kotlin.fir.NoMutableState
import org.jetbrains.kotlin.psi.KtImplementationDetail
import org.jetbrains.kotlin.syntax.SyntaxId
import org.jetbrains.kotlin.syntax.syntaxId
import org.jetbrains.kotlin.toKtLightSourceElement
import org.jetbrains.kotlin.util.getChildren
import org.jetbrains.kotlin.utils.addToStdlib.butIf
import org.jetbrains.kotlin.utils.addToStdlib.popLast

@NoMutableState
object FirLightTreeSyntaxComponent : FirSyntaxComponent<KtLightSourceElement>() {
    override val parserMode: ParserMode
        get() = ParserMode.LightTree

    override fun KtSourceElement.unwrap(): KtLightSourceElement {
        return this as? KtLightSourceElement ?: unwrapError(this@unwrap)
    }

    override fun KtSourceElement.forEachChildMatching(
        depth: Int,
        reverse: Boolean,
        isTargetType: (SyntaxId) -> Boolean,
        processChild: (KtSourceElement) -> Boolean,
    ) {
        val source = unwrap()
        val tree = source.treeStructure
        forEachChildMatching(
            source.lighterASTNode, depth, reverse, isTargetType,
            getSyntaxId = { @OptIn(KtImplementationDetail::class) it.tokenType.syntaxId() },
            getChildren = { it.getChildren(tree) },
        ) {
            processChild(it.toKtLightSourceElement(tree))
        }
    }
}

@NoMutableState
abstract class FirSyntaxComponent<T> : FirSessionComponent {
    abstract val parserMode: ParserMode
    abstract fun KtSourceElement.unwrap(): T

    protected fun unwrapError(actualSourceElement: KtSourceElement): Nothing =
        error("Parser mode $parserMode cannot process ${actualSourceElement::class.simpleName}")

    abstract fun KtSourceElement.forEachChildMatching(
        depth: Int,
        reverse: Boolean,
        isTargetType: (SyntaxId) -> Boolean,
        processChild: (KtSourceElement) -> Boolean,
    )

    protected inline fun <N> forEachChildMatching(
        root: N,
        depth: Int,
        reverse: Boolean,
        isTargetType: (SyntaxId) -> Boolean,
        getSyntaxId: (N) -> SyntaxId,
        getChildren: (N) -> List<N>,
        processChild: (N) -> Boolean,
    ) {
        val stack = mutableListOf(root to 0)
        while (stack.isNotEmpty()) {
            val (element, currentDepth) = stack.popLast()
            if (currentDepth != 0 && isTargetType(getSyntaxId(element)) && !processChild(element)) return
            if (currentDepth == depth) continue
            getChildren(element).butIf(!reverse) { it.asReversed() }.forEach { child ->
                stack += child to (currentDepth + 1)
            }
        }
    }
}

enum class ParserMode(val treeBased: Boolean) {
    Psi(treeBased = false),
    LightTree(treeBased = true),
    KmpTree(treeBased = true);

    companion object {
        val Default = LightTree
    }
}
