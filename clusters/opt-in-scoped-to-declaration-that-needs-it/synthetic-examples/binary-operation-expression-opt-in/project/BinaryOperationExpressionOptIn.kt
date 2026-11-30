package edict.examples.binaryoperation

import org.jetbrains.kotlin.KtPsiSourceElement
import org.jetbrains.kotlin.KtSourceElement
import org.jetbrains.kotlin.fir.FirSessionComponent
import org.jetbrains.kotlin.fir.NoMutableState
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtImplementationDetail
import org.jetbrains.kotlin.psi.KtIsExpression
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtPsiUtil
import org.jetbrains.kotlin.psi.KtWhenConditionInRange
import org.jetbrains.kotlin.psi.KtWhenConditionWithExpression
import org.jetbrains.kotlin.psi.KtWhenExpression
import org.jetbrains.kotlin.syntax.KotlinSyntaxNodeTypeIds
import org.jetbrains.kotlin.syntax.SyntaxId
import org.jetbrains.kotlin.syntax.syntaxId
import org.jetbrains.kotlin.toKtPsiSourceElement

@NoMutableState
abstract class FirSyntaxComponent<T> : FirSessionComponent {
    abstract fun KtSourceElement.unwrap(): T
    protected fun unwrapError(actualSourceElement: KtSourceElement): Nothing = error(actualSourceElement.toString())
    abstract fun KtSourceElement.forEachWhenConditionOperation(process: (expression: KtSourceElement, operation: SyntaxId) -> Unit)
}

@NoMutableState
object FirPsiSyntaxComponent : FirSyntaxComponent<KtPsiSourceElement>() {
    override fun KtSourceElement.unwrap(): KtPsiSourceElement {
        return this as? KtPsiSourceElement ?: unwrapError(this@unwrap)
    }

    override fun KtSourceElement.forEachWhenConditionOperation(process: (expression: KtSourceElement, operation: SyntaxId) -> Unit) {
        val whenExpression = unwrap().psi as? KtWhenExpression ?: return
        if (whenExpression.subjectExpression == null && whenExpression.subjectVariable == null) return
        for (entry in whenExpression.entries) {
            for (condition in entry.conditions) {
                val rawExpression = when (condition) {
                    is KtWhenConditionWithExpression -> condition.expression
                    is KtWhenConditionInRange -> condition.rangeExpression
                    else -> null
                } ?: continue
                if (rawExpression is KtParenthesizedExpression) continue
                val operation = when (val expression = KtPsiUtil.safeDeparenthesize(rawExpression)) {
                    is KtIsExpression -> KotlinSyntaxNodeTypeIds.IS_EXPRESSION
                    is KtBinaryExpression -> {
                        @OptIn(KtImplementationDetail::class)
                        expression.operationToken.syntaxId()
                    }
                    else -> continue
                }
                process(rawExpression.toKtPsiSourceElement(), operation)
            }
        }
    }
}
