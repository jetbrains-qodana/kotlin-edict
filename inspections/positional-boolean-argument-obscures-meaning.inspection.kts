import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiErrorElement
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.components.expressionType
import org.jetbrains.kotlin.analysis.api.components.resolveToCall
import org.jetbrains.kotlin.analysis.api.components.resolveToSymbol
import org.jetbrains.kotlin.analysis.api.components.type
import org.jetbrains.kotlin.analysis.api.resolution.KaSuccessCallInfo
import org.jetbrains.kotlin.analysis.api.resolution.successfulFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbolOrigin
import org.jetbrains.kotlin.analysis.api.types.KaErrorType
import org.jetbrains.kotlin.idea.references.KtReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.*

val predicateOperators = setOf(
    KtTokens.EQEQ, KtTokens.EXCLEQ, KtTokens.EQEQEQ, KtTokens.EXCLEQEQEQ,
    KtTokens.LT, KtTokens.LTEQ, KtTokens.GT, KtTokens.GTEQ,
    KtTokens.IN_KEYWORD, KtTokens.NOT_IN, KtTokens.ANDAND, KtTokens.OROR, KtTokens.ELVIS,
)

val overloadableBinaryOperators = setOf(
    KtTokens.IDENTIFIER, KtTokens.LT, KtTokens.LTEQ, KtTokens.GT, KtTokens.GTEQ,
    KtTokens.IN_KEYWORD, KtTokens.NOT_IN, KtTokens.PLUS, KtTokens.MINUS, KtTokens.MUL,
    KtTokens.DIV, KtTokens.PERC, KtTokens.RANGE, KtTokens.RANGE_UNTIL,
)

val explicitConditionCalls = setOf(
    "kotlin.assert", "kotlin.check", "kotlin.require", "kotlin.test.assertTrue", "kotlin.test.assertFalse",
    "kotlin.test.Asserter.assertTrue",
    "kotlin.Boolean.and", "kotlin.Boolean.or", "kotlin.Boolean.xor",
)

fun isLiteralOrComputedCondition(expression: KtExpression?): Boolean = when (expression) {
    is KtConstantExpression -> expression.node.elementType == org.jetbrains.kotlin.KtNodeTypes.BOOLEAN_CONSTANT
    is KtIsExpression, is KtIfExpression, is KtWhenExpression, is KtCallExpression -> true
    is KtQualifiedExpression -> expression.selectorExpression is KtCallExpression
    is KtBinaryExpression -> expression.operationToken in predicateOperators || expression.operationToken == KtTokens.IDENTIFIER
    is KtPrefixExpression -> expression.operationToken == KtTokens.EXCL
    else -> false
}

val positionalBooleanArgument = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val candidates = file.descendantsOfType<KtCallElement>().mapNotNull { call ->
        ProgressManager.checkCanceled()
        val expressions = call.valueArguments.mapNotNull argument@{ argument ->
            if (argument.isNamed()) return@argument null
            val expression = argument.getArgumentExpression() ?: return@argument null
            expression.takeIf { isLiteralOrComputedCondition(KtPsiUtil.deparenthesize(it)) }
        }
        (call to expressions).takeIf { expressions.isNotEmpty() }
    }.toList()
    if (candidates.isEmpty()) return@localInspection

    val problems = analyze(file) {
        val possibleProblems = buildList {
            for ((call, expressions) in candidates) {
                ProgressManager.checkCanceled()
                val resolved = call.resolveToCall()?.successfulFunctionCallOrNull() ?: continue
                val target = resolved.symbol
                if (!target.hasStableParameterNames) continue
                if (target.origin == KaSymbolOrigin.JAVA_SOURCE || target.origin == KaSymbolOrigin.JAVA_LIBRARY) continue
                if (target.callableId?.asSingleFqName()?.asString() in explicitConditionCalls) continue
                val mapping = resolved.valueArgumentMapping
                for (expression in expressions) {
                    ProgressManager.checkCanceled()
                    val parameter = (mapping[expression] ?: mapping[KtPsiUtil.deparenthesize(expression)])?.symbol ?: continue
                    if (parameter.isVararg || parameter.name.isSpecial) continue
                    val parameterType = parameter.returnType
                    if (parameterType.expandedSymbol?.getFQN() != "kotlin.Boolean" || parameterType.isNullable) continue
                    if (expression.expressionType?.expandedSymbol?.getFQN() != "kotlin.Boolean") continue
                    add(expression to parameter.name.asString())
                }
            }
        }

        val visited = HashSet<PsiElement>()
        val unresolvedSubtrees = HashSet<PsiElement>()
        val pending = ArrayDeque<PsiElement>()
        for ((expression, _) in possibleProblems) {
            pending.addLast(expression)
            while (pending.isNotEmpty()) {
                ProgressManager.checkCanceled()
                val element = pending.removeLast()
                if (!visited.add(element)) continue
                val unresolved = when (element) {
                    is PsiErrorElement -> true
                    is KtCallElement, is KtArrayAccessExpression, is KtWhenConditionInRange ->
                        (element as KtElement).resolveToCall()?.successfulFunctionCallOrNull() == null
                    is KtNameReferenceExpression -> element.references.none { it is KtReference && it.resolveToSymbol() != null }
                    is KtTypeReference -> element.type is KaErrorType
                    is KtBinaryExpression -> element.expressionType is KaErrorType ||
                        (element.operationToken in overloadableBinaryOperators && element.resolveToCall()?.successfulFunctionCallOrNull() == null)
                    is KtUnaryExpression -> element.expressionType is KaErrorType ||
                        (element.operationToken != KtTokens.EXCLEXCL && element.resolveToCall() !is KaSuccessCallInfo)
                    else -> false
                }
                if (unresolved) {
                    var ancestor: PsiElement? = element
                    while (ancestor != null && ancestor != file && unresolvedSubtrees.add(ancestor)) {
                        ProgressManager.checkCanceled()
                        ancestor = ancestor.parent
                    }
                }
                var child = element.firstChild
                while (child != null) {
                    pending.addLast(child)
                    child = child.nextSibling
                }
            }
        }
        possibleProblems.filterNot { (expression, _) -> expression in unresolvedSubtrees }
    }
    for ((expression, parameterName) in problems) {
        inspection.registerProblem(expression, "Name the Boolean argument '$parameterName' to make its role clear")
    }
}

listOf(
    InspectionKts(
        id = "positional-boolean-argument-obscures-meaning",
        language = "kotlin",
        localTool = positionalBooleanArgument,
        name = "Positional Boolean literal or condition",
        htmlDescription = """
            <p>Reports positional Boolean literals and inline conditions, including predicate calls, passed to fixed, non-null Boolean parameters of Kotlin calls.
            The value shows whether a condition is true, but it may not show what the parameter controls.</p>
            <p>Name the argument to make that role visible at the call site, for example, use
            <code>configure(cacheEnabled = true)</code> instead of <code>configure(true)</code>.
            Standard Kotlin assertions, precondition checks, and Boolean operations already state the role of the operand.</p>
        """.trimIndent(),
        level = HighlightDisplayLevel.WEAK_WARNING,
    ),
)
