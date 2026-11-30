package edict.examples.traversalcallback

import com.intellij.psi.util.elementType
import org.jetbrains.kotlin.KtPsiSourceElement
import org.jetbrains.kotlin.KtSourceElement
import org.jetbrains.kotlin.fir.FirSessionComponent
import org.jetbrains.kotlin.fir.NoMutableState
import org.jetbrains.kotlin.psi.KtImplementationDetail
import org.jetbrains.kotlin.psi.psiUtil.allChildren
import org.jetbrains.kotlin.syntax.BasicSyntaxElementTypeIds
import org.jetbrains.kotlin.syntax.SyntaxId
import org.jetbrains.kotlin.syntax.syntaxId
import org.jetbrains.kotlin.toKtPsiSourceElement
import org.jetbrains.kotlin.utils.addToStdlib.butIf
import org.jetbrains.kotlin.utils.addToStdlib.popLast

@NoMutableState
object FirPsiSyntaxComponent : FirSyntaxComponent<KtPsiSourceElement>() {
    override fun KtSourceElement.unwrap(): KtPsiSourceElement {
        return this as? KtPsiSourceElement ?: unwrapError(this@unwrap)
    }

    override fun KtSourceElement.forEachChildMatching(
        depth: Int,
        reverse: Boolean,
        isTargetType: (SyntaxId) -> Boolean,
        processChild: (KtSourceElement) -> Boolean,
    ) {
        forEachChildMatching(
            unwrap().psi, depth, reverse, isTargetType,
            getSyntaxId = { @OptIn(KtImplementationDetail::class) (it.elementType?.syntaxId() ?: BasicSyntaxElementTypeIds.NO_ID) },
            getChildren = { it.allChildren.toList() },
        ) {
            processChild(it.toKtPsiSourceElement())
        }
    }
}

@NoMutableState
abstract class FirSyntaxComponent<T> : FirSessionComponent {
    abstract fun KtSourceElement.unwrap(): T
    protected fun unwrapError(actualSourceElement: KtSourceElement): Nothing = error(actualSourceElement.toString())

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
            if (currentDepth != 0 && isTargetType(getSyntaxId(element)) && !processChild(element)) {
                return
            }
            if (currentDepth == depth) {
                continue
            }
            getChildren(element).butIf(!reverse) { it.asReversed() }.forEach { child ->
                stack += child to (currentDepth + 1)
            }
        }
    }
}
