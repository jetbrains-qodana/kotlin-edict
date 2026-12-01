import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.KtNodeTypes
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.components.resolveToCall
import org.jetbrains.kotlin.analysis.api.resolution.KaSuccessCallInfo
import org.jetbrains.kotlin.analysis.api.resolution.singleFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.symbols.KaFunctionSymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaErrorType
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.*

class Routine {
    val calls = mutableListOf<Pair<KtCallExpression, String>>()
    val discards = mutableListOf<PsiElement>()
}

fun KtCallExpression.calleeName(): String? = (calleeExpression as? KtSimpleNameExpression)?.getReferencedName()

fun KtExpression?.selectorCall(): KtCallExpression? = when (val expression = KtPsiUtil.deparenthesize(this)) {
    is KtCallExpression -> expression
    is KtQualifiedExpression -> expression.selectorExpression as? KtCallExpression
    else -> null
}

fun KaSession.functionSymbol(call: KtCallExpression): KaFunctionSymbol? =
    (call.resolveToCall() as? KaSuccessCallInfo)?.singleFunctionCallOrNull()?.signature?.symbol

fun KaFunctionSymbol.qualifiedName(): String? = callableId?.asSingleFqName()?.asString()

fun KaSession.isGoldenComparison(symbol: KaFunctionSymbol): Boolean = when (symbol.qualifiedName()) {
    "org.jetbrains.kotlin.test.Assertions.assertEqualsToFile",
    "org.jetbrains.kotlin.test.services.JUnit5Assertions.assertEqualsToFile",
    "org.jetbrains.kotlin.analysis.test.data.manager.ManagedTestAssertions.assertEqualsToTestDataFile" -> true
    else -> {
        symbol.qualifiedName()?.substringAfterLast('.') == "assertEqualsToTestOutputFile" &&
                symbol.valueParameters.any { it.name.asString() == "actual" && it.returnType.isStringType } &&
                symbol.valueParameters.any { it.name.asString() == "extension" && it.returnType.isStringType }
    }
}

fun KtExpression?.isNullLiteral(): Boolean = this is KtConstantExpression && node.elementType == KtNodeTypes.NULL

fun KaSession.hasFailingOrUnresolvedNullGuard(expression: KtExpression): Boolean {
    var operand = expression
    while (operand.parent is KtParenthesizedExpression) {
        operand = operand.parent as KtParenthesizedExpression
    }
    return when (val parent = operand.parent) {
        is KtPostfixExpression -> parent.operationToken == KtTokens.EXCLEXCL && parent.baseExpression == operand
        is KtBinaryExpression -> hasFailingOrUnresolvedElvisFallback(parent, operand)
        is KtValueArgument -> hasFailingOrUnresolvedNullCheck(parent, operand)
        else -> false
    }
}

fun KaSession.hasFailingOrUnresolvedNullCheck(argument: KtValueArgument, operand: KtExpression): Boolean {
    if (argument.getArgumentExpression() != operand) return false
    val arguments = argument.parent as? KtValueArgumentList ?: return false
    val call = arguments.parent as? KtCallExpression ?: return false
    val name = call.calleeName()
    if (name != "checkNotNull" && name != "requireNotNull") return false
    val argumentName = argument.getArgumentName()?.asName?.asString()
    if (argumentName != null && argumentName != "value") return false
    if (argumentName == null && PsiTreeUtil.getPrevSiblingOfType(argument, KtValueArgument::class.java) != null) return false
    val symbol = functionSymbol(call) ?: return true
    val qualifiedName = symbol.qualifiedName()
    return qualifiedName == "kotlin.checkNotNull" || qualifiedName == "kotlin.requireNotNull"
}

fun KaSession.hasFailingOrUnresolvedElvisFallback(elvis: KtBinaryExpression, operand: KtExpression): Boolean {
    if (elvis.operationToken != KtTokens.ELVIS || elvis.left != operand) return false
    val fallback = KtPsiUtil.deparenthesize(elvis.right) ?: return true
    if (fallback is KtThrowExpression) return true
    if (fallback is KtBreakExpression || fallback is KtContinueExpression || fallback is KtReturnExpression) return false
    val fallbackType = fallback.expressionType ?: return true
    if (fallbackType is KaErrorType) return true
    val call = fallback.selectorCall() ?: return fallbackType.isNothingType
    val symbol = functionSymbol(call) ?: return true
    return symbol.returnType.isNothingType
}

fun KaSession.discardingCatch(clause: KtCatchClause, nullGuardByTry: MutableMap<KtTryExpression, Boolean>): PsiElement? {
    val body = clause.catchBody as? KtBlockExpression ?: return null
    val statements = body.statements
    val returnsNull = KtPsiUtil.deparenthesize(statements.singleOrNull()).isNullLiteral()
    if (statements.isNotEmpty() && !returnsNull) return null
    val parameter = clause.catchParameter ?: return null
    val type = parameter.typeReference?.type as? KaClassType ?: return null
    if (type.symbol == null) return null
    val expression = clause.parent as? KtTryExpression ?: return null
    if (returnsNull && nullGuardByTry.getOrPut(expression) { hasFailingOrUnresolvedNullGuard(expression) }) return null
    return clause
}

fun KaSession.discardedResult(call: KtCallExpression): PsiElement? {
    val access = call.parent as? KtQualifiedExpression ?: return null
    if (access.selectorExpression != call) return null
    val producer = access.receiverExpression.selectorCall() ?: return null
    if (producer.calleeName() != "runCatching") return null
    if (functionSymbol(call)?.qualifiedName() != "kotlin.Result.getOrNull" ||
        functionSymbol(producer)?.qualifiedName() != "kotlin.runCatching" ||
        hasFailingOrUnresolvedNullGuard(access)
    ) return null
    return call.calleeExpression
}

val goldenCallNames = setOf("assertEqualsToTestOutputFile", "assertEqualsToTestDataFile", "assertEqualsToFile")

val tool = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val routines = linkedMapOf<KtNamedFunction, Routine>()
    val pendingCatches = mutableListOf<Pair<Routine, KtCatchClause>>()
    val pendingResults = mutableListOf<Pair<Routine, KtCallExpression>>()

    file.accept(object : KtTreeVisitorVoid() {
        private var routine: Routine? = null

        override fun visitElement(element: PsiElement) {
            ProgressManager.checkCanceled()
            super.visitElement(element)
        }

        override fun visitNamedFunction(function: KtNamedFunction) {
            val enclosing = routine
            if (!function.isLocal && function.name != null) {
                routine = routines.getOrPut(function) { Routine() }
            }
            super.visitNamedFunction(function)
            routine = enclosing
        }

        override fun visitCallExpression(expression: KtCallExpression) {
            val owner = routine
            val name = expression.calleeName()
            if (owner != null && name != null) {
                owner.calls.add(expression to name)
                if (name == "getOrNull") pendingResults.add(owner to expression)
            }
            super.visitCallExpression(expression)
        }

        override fun visitCatchSection(catchClause: KtCatchClause) {
            routine?.let { pendingCatches.add(it to catchClause) }
            super.visitCatchSection(catchClause)
        }
    })

    if ((pendingCatches.isEmpty() && pendingResults.isEmpty()) ||
        routines.values.none { routine -> routine.calls.any { (_, name) -> name in goldenCallNames } }
    ) return@localInspection

    analyze(file) {
        val nullGuardByTry = mutableMapOf<KtTryExpression, Boolean>()
        for ((owner, clause) in pendingCatches) discardingCatch(clause, nullGuardByTry)?.let(owner.discards::add)
        for ((owner, call) in pendingResults) discardedResult(call)?.let(owner.discards::add)
        val suspect = routines.filterValues { it.discards.isNotEmpty() }.keys
        if (suspect.isEmpty()) return@analyze

        val golden = routines.filterValues { routine ->
            routine.calls.any { (call, name) ->
                name in goldenCallNames && functionSymbol(call)?.let { isGoldenComparison(it) } == true
            }
        }.keys
        if (golden.isEmpty()) return@analyze

        val suspectNames = suspect.mapNotNullTo(hashSetOf()) { it.name }
        val goldenNames = golden.mapNotNullTo(hashSetOf()) { it.name }
        val reported = suspect.intersect(golden).toMutableSet()
        for ((function, routine) in routines) {
            if (function !in suspect && function !in golden) continue
            for ((call, name) in routine.calls) {
                val againstGolden = function in suspect && name in goldenNames
                val againstSuspect = function in golden && name in suspectNames
                if (!againstGolden && !againstSuspect) continue
                val target = functionSymbol(call)?.psi as? KtNamedFunction ?: continue
                if (againstGolden && target in golden) reported.add(function)
                if (againstSuspect && target in suspect) reported.add(target)
            }
        }

        for (function in reported) {
            val routine = routines.getValue(function)
            for (element in routine.discards) {
                inspection.registerProblem(element, "Exception discarded in a golden-test routine")
            }
        }
    }
}

listOf(
    InspectionKts(
        id = "discarded-exceptions-in-golden-test-routines",
        name = "Discarded exceptions in golden-test routines",
        localTool = tool,
        language = "kotlin",
        level = HighlightDisplayLevel.WARNING,
        htmlDescription = """
            <html><body>
            <p>Reports empty or null-only catches and direct <code>runCatching { ... }.getOrNull()</code>
            conversions in routines that perform a recognized golden-file comparison, call such a routine,
            or are directly called by one in the same file. Immediate null guards such as <code>!!</code>,
            <code>checkNotNull</code>, and a throwing Elvis fallback are excluded. The check does not trace
            values into the comparison.</p>
            <p>Discarding failures can make a crash look like missing output. Let unexpected exceptions fail
            the test, or preserve their details when the failure is part of the expected output.</p>
            </body></html>
        """.trimIndent(),
    ),
)
