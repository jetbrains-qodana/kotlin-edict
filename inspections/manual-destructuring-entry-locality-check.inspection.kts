import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.*
import org.jetbrains.kotlin.analysis.api.symbols.KaConstructorSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSyntheticJavaPropertySymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaVariableSymbol
import org.jetbrains.kotlin.analysis.api.types.*
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.psi.*

fun classId(name: String): ClassId = ClassId.topLevel(FqName(name))

val localSymbolClass = classId("org.jetbrains.kotlin.analysis.api.fir.symbols.KaFirLocalVariableSymbol")
val propertySymbolClass = classId("org.jetbrains.kotlin.analysis.api.symbols.KaKotlinPropertySymbol")
val entryClass = classId("org.jetbrains.kotlin.psi.KtDestructuringDeclarationEntry")
val destructuringClass = classId("org.jetbrains.kotlin.psi.KtDestructuringDeclaration")
val psiElementClass = classId("com.intellij.psi.PsiElement")
val scriptClass = classId("org.jetbrains.kotlin.psi.KtScript")
val containerClasses = setOf(
    scriptClass,
    classId("org.jetbrains.kotlin.psi.KtFile"),
    classId("org.jetbrains.kotlin.psi.KtClassBody"),
    classId("org.jetbrains.kotlin.psi.KtCodeFragment"),
    classId("org.jetbrains.kotlin.psi.KtBlockExpression"),
)
val guardFqNames = setOf("kotlin.assert", "kotlin.check", "kotlin.require")

fun hasParentSelector(expression: KtQualifiedExpression): Boolean =
    (expression.selectorExpression as? KtNameReferenceExpression)?.getReferencedName() == "parent"

fun directStatement(expression: KtExpression?): KtExpression? {
    val branch = KtPsiUtil.deparenthesize(expression)
    val single = if (branch is KtBlockExpression) branch.statements.singleOrNull() else branch
    return KtPsiUtil.deparenthesize(single)
}

fun directCall(expression: KtExpression?): KtCallExpression? {
    val statement = directStatement(expression)
    val value = KtPsiUtil.deparenthesize(if (statement is KtReturnExpression) statement.returnedExpression else statement)
    return (if (value is KtQualifiedExpression) value.selectorExpression else value) as? KtCallExpression
}

fun directReturn(expression: KtExpression?): KtReturnExpression? =
    directStatement(expression) as? KtReturnExpression

@OptIn(KaExperimentalApi::class)
fun KaSession.haveSameReturnTarget(first: KtReturnExpression, second: KtReturnExpression): Boolean {
    val target = first.resolveSymbol() ?: return false
    return second.resolveSymbol() == target
}

fun KaSession.isDirectlyAbrupt(expression: KtExpression?): Boolean {
    val statement = directStatement(expression) ?: return false
    if (statement is KtThrowExpression) return true
    if (statement is KtReturnExpression) return false
    val call = directCall(statement) ?: return false
    if (call.resolveToCall()?.successfulFunctionCallOrNull() == null) return false
    return statement.expressionType == builtinTypes.nothing
}

fun isContainerSubject(subject: KtExpression?): Boolean =
    subject is KtNameReferenceExpression || subject is KtQualifiedExpression && hasParentSelector(subject)

fun typeTests(condition: KtExpression?): Sequence<KtIsExpression> = sequence {
    val pending = ArrayDeque<KtExpression>()
    condition?.let(pending::addLast)
    while (pending.isNotEmpty()) {
        ProgressManager.checkCanceled()
        when (val part = KtPsiUtil.deparenthesize(pending.removeLast())) {
            is KtIsExpression -> {
                if (part.typeReference != null && isContainerSubject(KtPsiUtil.deparenthesize(part.leftHandSide))) yield(part)
            }
            is KtBinaryExpression -> if (part.operationToken == KtTokens.ANDAND || part.operationToken == KtTokens.OROR) {
                part.right?.let(pending::addLast)
                part.left?.let(pending::addLast)
            }
            is KtPrefixExpression -> if (part.operationToken == KtTokens.EXCL) {
                part.baseExpression?.let(pending::addLast)
            }
        }
    }
}

fun KaSession.checksPsiParent(expression: KtQualifiedExpression): Boolean {
    val property = expression.resolveToCall()?.successfulVariableAccessCall()?.symbol as? KaSyntheticJavaPropertySymbol ?: return false
    return property.javaGetterSymbol.name.asString() == "getParent" &&
        expression.receiverExpression.expressionType?.withNullability(false)?.isSubtypeOf(psiElementClass) == true
}

fun KaSession.isConstructorContainerAccess(expression: KtQualifiedExpression, checkedClass: ClassId): Boolean {
    if (!checksPsiParent(expression)) return false
    val receiver = KtPsiUtil.deparenthesize(expression.receiverExpression) ?: return false
    if (receiver.expressionType?.withNullability(false)?.isSubtypeOf(destructuringClass) == true) return true
    val precedingParent = receiver as? KtQualifiedExpression ?: return false
    if (!hasParentSelector(precedingParent) || !checksPsiParent(precedingParent)) return false
    if (checkedClass == scriptClass) return true
    val baseType = precedingParent.receiverExpression.expressionType?.withNullability(false) ?: return false
    return baseType.isSubtypeOf(destructuringClass) || baseType.isSubtypeOf(entryClass)
}

fun KaSession.isManualContainerTest(
    typeReference: KtTypeReference?,
    subject: KtExpression?,
    constructorGuard: Boolean = false,
): Boolean {
    val checkedClass = (typeReference?.type?.fullyExpandedType as? KaClassType)?.classId ?: return false
    if (checkedClass !in containerClasses) return false
    if (subject is KtQualifiedExpression) {
        return if (constructorGuard) isConstructorContainerAccess(subject, checkedClass) else checksPsiParent(subject)
    }
    if (subject !is KtNameReferenceExpression || constructorGuard || checkedClass == scriptClass) return false
    return subject.resolveToCall()?.successfulVariableAccessCall() != null &&
        subject.expressionType?.withNullability(false)?.isSubtypeOf(psiElementClass) == true
}

fun KaSession.isManualContainerTest(test: KtIsExpression, constructorGuard: Boolean = false): Boolean =
    isManualContainerTest(test.typeReference, KtPsiUtil.deparenthesize(test.leftHandSide), constructorGuard)

fun KaSession.entryArgument(call: KaFunctionCall<*>): KaVariableSymbol? {
    val argument = call.valueArgumentMapping.entries.singleOrNull { (_, parameter) ->
        (parameter.returnType.fullyExpandedType as? KaClassType)?.classId == entryClass
    }?.key ?: return null
    val reference = KtPsiUtil.deparenthesize(argument) as? KtNameReferenceExpression ?: return null
    return reference.resolveToCall()?.successfulVariableAccessCall()?.symbol
}

fun KaSession.chooseBetweenEntrySymbols(first: KtCallExpression, second: KtCallExpression): Boolean {
    val firstCall = first.resolveToCall()?.successfulFunctionCallOrNull() ?: return false
    val secondCall = second.resolveToCall()?.successfulFunctionCallOrNull() ?: return false
    val firstIsLocal = (firstCall.symbol as? KaConstructorSymbol)?.containingClassId == localSymbolClass
    val secondIsLocal = (secondCall.symbol as? KaConstructorSymbol)?.containingClassId == localSymbolClass
    if (firstIsLocal == secondIsLocal) return false
    val nonLocalCall = if (firstIsLocal) secondCall else firstCall
    if (!nonLocalCall.symbol.returnType.isSubtypeOf(propertySymbolClass)) return false
    val entry = entryArgument(firstCall) ?: return false
    return entryArgument(secondCall) == entry
}

val localityInspection = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    file.descendantsOfType<KtIfExpression>().forEach { choice ->
        ProgressManager.checkCanceled()
        val otherwise = choice.`else`
        val earlyReturns = if (otherwise == null) {
            if (choice.parent !is KtBlockExpression) return@forEach
            val firstReturn = directReturn(choice.then) ?: return@forEach
            val next = PsiTreeUtil.skipWhitespacesAndCommentsForward(choice) as? KtReturnExpression ?: return@forEach
            firstReturn to next
        } else null
        val (first, second) = if (otherwise != null) {
            directCall(choice.then) to directCall(otherwise)
        } else {
            if (earlyReturns == null) return@forEach
            directCall(earlyReturns.first) to directCall(earlyReturns.second)
        }
        if (first == null || second == null) return@forEach
        val tests = typeTests(choice.condition).iterator()
        if (!tests.hasNext()) return@forEach
        val manualTest = analyze(choice) {
            if (!chooseBetweenEntrySymbols(first, second)) return@analyze null
            if (earlyReturns != null && !haveSameReturnTarget(earlyReturns.first, earlyReturns.second)) return@analyze null
            tests.asSequence().firstOrNull { isManualContainerTest(it) }
        } ?: return@forEach
        inspection.registerProblem(manualTest, "Use hasNonLocalEntries to choose the symbol for this destructuring entry")
    }
    file.descendantsOfType<KtWhenExpression>().forEach { choice ->
        ProgressManager.checkCanceled()
        val subject = KtPsiUtil.deparenthesize(choice.subjectExpression)
        if (!isContainerSubject(subject)) return@forEach
        val branches = choice.entries
        val fallback = branches.lastOrNull()?.takeIf { it.isElse } ?: return@forEach
        val second = directCall(fallback.expression) ?: return@forEach
        if (branches.none { branch ->
                ProgressManager.checkCanceled()
                branch.conditions.any { it is KtWhenConditionIsPattern } && directCall(branch.expression) != null
            }
        ) return@forEach
        val manualTest = analyze(choice) {
            var tested: KtWhenEntry? = null
            for (branch in branches) {
                ProgressManager.checkCanceled()
                if (branch === fallback) break
                if (branches.size > 2 && isDirectlyAbrupt(branch.expression)) continue
                if (tested != null) return@analyze null
                tested = branch
            }
            val testedBranch = tested ?: return@analyze null
            val tests = testedBranch.conditions.filterIsInstance<KtWhenConditionIsPattern>()
            if (tests.isEmpty()) return@analyze null
            val first = directCall(testedBranch.expression) ?: return@analyze null
            if (!chooseBetweenEntrySymbols(first, second)) return@analyze null
            tests.firstOrNull {
                ProgressManager.checkCanceled()
                isManualContainerTest(it.typeReference, subject)
            }
        } ?: return@forEach
        inspection.registerProblem(manualTest, "Use hasNonLocalEntries to choose the symbol for this destructuring entry")
    }
    file.descendantsOfType<KtSecondaryConstructor>().forEach { constructor ->
        ProgressManager.checkCanceled()
        val guards = constructor.bodyExpression?.statements.orEmpty().mapNotNull { statement ->
            ProgressManager.checkCanceled()
            val call = directCall(statement)
            val condition = if (call != null) {
                val callee = call.calleeExpression as? KtNameReferenceExpression ?: return@mapNotNull null
                if ("kotlin.${callee.getReferencedName()}" !in guardFqNames) return@mapNotNull null
                call.valueArguments.firstOrNull()?.getArgumentExpression()
            } else {
                val guard = statement as? KtIfExpression ?: return@mapNotNull null
                if (guard.`else` != null || directStatement(guard.then) !is KtThrowExpression) return@mapNotNull null
                guard.condition
            }
            val tests = typeTests(condition).iterator()
            if (tests.hasNext()) call to tests else null
        }
        if (guards.isEmpty()) return@forEach
        analyze(constructor) {
            val symbol = constructor.symbol
            if (symbol.containingClassId != localSymbolClass || symbol.valueParameters.none {
                    (it.returnType.fullyExpandedType as? KaClassType)?.classId == entryClass
                }
            ) return@analyze
            for ((guard, tests) in guards) {
                ProgressManager.checkCanceled()
                if (guard != null) {
                    val guardName = guard.resolveToCall()?.successfulFunctionCallOrNull()?.symbol?.callableId?.asSingleFqName()?.asString()
                    if (guardName !in guardFqNames) continue
                }
                val manualTest = tests.asSequence().firstOrNull { isManualContainerTest(it, constructorGuard = true) } ?: continue
                inspection.registerProblem(manualTest, "Use hasNonLocalEntries to check destructuring-entry locality in this constructor")
            }
        }
    }
}

listOf(
    InspectionKts(
        id = "manual-destructuring-entry-locality-check",
        name = "Manual destructuring-entry locality check",
        language = "kotlin",
        localTool = localityInspection,
        htmlDescription = """
            <html><body>
            Reports manual PSI-container type tests in conditions that choose the FIR property or local-variable symbol
            for a destructuring entry, and in validation guards in the FIR local-variable symbol's entry constructor.
            Prefer <code>hasNonLocalEntries</code> so file, class, script, and code-fragment locality is handled consistently.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
