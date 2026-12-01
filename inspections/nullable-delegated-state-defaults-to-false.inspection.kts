import com.intellij.openapi.progress.ProgressManager
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.components.expressionType
import org.jetbrains.kotlin.analysis.api.components.resolveToCall
import org.jetbrains.kotlin.analysis.api.resolution.KaCallableMemberCall
import org.jetbrains.kotlin.analysis.api.resolution.KaVariableAccessCall
import org.jetbrains.kotlin.analysis.api.resolution.successfulCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.successfulFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaErrorType
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.analysis.api.types.isMarkedNullable
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.*

fun KtExpression?.withoutParentheses(): KtExpression? {
    var expression = this
    while (expression is KtParenthesizedExpression) expression = expression.expression
    return expression
}

fun KtExpression?.isBooleanLiteral(): Boolean =
    this is KtConstantExpression && (textMatches("true") || textMatches("false"))

fun KtExpression?.isFalseLiteral(): Boolean =
    this is KtConstantExpression && textMatches("false")

fun KtExpression.isDirectResult(cache: MutableMap<KtExpression, Boolean>): Boolean {
    var result = this
    val path = mutableListOf<KtExpression>()
    fun findResult(): Boolean {
        while (true) {
            ProgressManager.checkCanceled()
            cache[result]?.let { return it }
            path += result
            result = when (val parent = result.parent) {
                is KtParenthesizedExpression -> parent
                is KtWhenEntry -> {
                    if (parent.expression != result) return false
                    parent.parent as? KtWhenExpression ?: return false
                }
                is KtReturnExpression -> return parent.returnedExpression == result &&
                        (parent.getTargetLabel() == null || analyze(parent) { resolvesReturnTarget(parent) })
                is KtNamedFunction -> return !parent.hasBlockBody() && parent.bodyExpression == result
                is KtPropertyAccessor -> return !parent.hasBlockBody() && parent.bodyExpression == result
                else -> return false
            }
        }
    }
    val isResult = findResult()
    for (expression in path) cache[expression] = isResult
    return isResult
}

fun KaSession.resolvesReturnTarget(expression: KtReturnExpression): Boolean =
    expression.getTargetLabel()?.let { it.mainReference.resolve() != null } ?: true

fun KaSession.isKnownNullable(type: KaType?): Boolean = type != null && type !is KaErrorType && type.isMarkedNullable

fun KtExpression.canContainSafeAccess(): Boolean {
    var current = this
    while (true) {
        ProgressManager.checkCanceled()
        current = when (current) {
            is KtParenthesizedExpression -> current.expression ?: return false
            is KtBinaryExpressionWithTypeRHS -> current.left
            is KtSafeQualifiedExpression -> return true
            else -> return false
        }
    }
}

fun KtProperty?.isMutableDelegatedProperty(): Boolean = this != null && isVar && hasDelegate()

fun KaSession.hasNullableDelegatedReceiver(value: KtExpression): Boolean {
    var current = value
    var insideSafeReceiver = false
    while (true) {
        ProgressManager.checkCanceled()
        when (current) {
            is KtParenthesizedExpression -> current = current.expression ?: return false
            is KtBinaryExpressionWithTypeRHS -> {
                if (current.right == null || !isKnownNullable(current.expressionType)) return false
                current = current.left
            }
            is KtSafeQualifiedExpression -> {
                when (val selector = current.selectorExpression) {
                    is KtNameReferenceExpression -> {
                        val call: KaCallableMemberCall<*, *> =
                            selector.resolveToCall()?.successfulCallOrNull<KaVariableAccessCall>() ?: return false
                        val signature = call.partiallyAppliedSymbol.signature
                        if (insideSafeReceiver && (signature.symbol.psi as? KtProperty).isMutableDelegatedProperty() &&
                            isKnownNullable(signature.returnType)
                        ) return true
                    }
                    is KtCallExpression -> if (selector.resolveToCall()?.successfulFunctionCallOrNull() == null) return false
                    else -> return false
                }
                insideSafeReceiver = true
                current = current.receiverExpression
            }
            else -> {
                if (!insideSafeReceiver) return false
                val reference = when (current) {
                    is KtNameReferenceExpression -> current
                    is KtDotQualifiedExpression -> current.selectorExpression as? KtNameReferenceExpression
                    else -> null
                } ?: return false
                return (reference.mainReference.resolve() as? KtProperty).isMutableDelegatedProperty() &&
                        isKnownNullable(current.expressionType)
            }
        }
    }
}

val delegatedStateDefaultsToFalse = localInspection { file, inspection ->
    if (file !is KtFile) return@localInspection
    val directResults = mutableMapOf<KtExpression, Boolean>()
    for (binary in file.descendantsOfType<KtBinaryExpression>()) {
        ProgressManager.checkCanceled()
        val operation = binary.operationToken
        if (operation != KtTokens.ELVIS && operation != KtTokens.EQEQ) continue
        val left = binary.left.withoutParentheses() ?: continue
        val right = binary.right.withoutParentheses() ?: continue
        val earlyReturn = operation == KtTokens.ELVIS && right is KtReturnExpression &&
                right.returnedExpression.withoutParentheses().isFalseLiteral()
        val input = when (operation) {
            KtTokens.ELVIS -> if (earlyReturn || right.isFalseLiteral()) left else continue
            KtTokens.EQEQ -> when {
                right.isBooleanLiteral() -> left
                left.isBooleanLiteral() -> right
                else -> continue
            }
            else -> continue
        }
        if (!input.canContainSafeAccess()) continue
        if (!earlyReturn && !binary.isDirectResult(directResults)) continue
        val matches = analyze(binary) {
            val inputType = input.expressionType
            if (!isKnownNullable(inputType)) return@analyze false
            if (!earlyReturn && (inputType as? KaClassType)?.classId?.asSingleFqName()?.asString() != "kotlin.Boolean") {
                return@analyze false
            }
            if (earlyReturn && !resolvesReturnTarget(right as KtReturnExpression)) return@analyze false
            hasNullableDelegatedReceiver(input)
        }
        if (matches) inspection.registerProblem(binary.operationReference, "Missing delegated state produces a false result")
    }
}

listOf(
    InspectionKts(
        id = "nullable-delegated-state-defaults-to-false",
        localTool = delegatedStateDefaultsToFalse,
        language = "kotlin",
        name = "Nullable delegated state defaults to false",
        htmlDescription = """
            <html><body>
            Reports Boolean results that become false when a safe access encounters a null mutable delegated property.
            It checks safe accesses whose nullable result is compared to a Boolean literal, defaulted to false,
            or guarded by an Elvis expression that returns false.
            If the property is required for the decision, a null check that fails explicitly can distinguish
            missing initialization from an ordinary false result.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
