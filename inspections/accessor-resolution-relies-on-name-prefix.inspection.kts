import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiComment
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.KaCallableMemberCall
import org.jetbrains.kotlin.analysis.api.resolution.KaExplicitReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.KaFunctionCall
import org.jetbrains.kotlin.analysis.api.resolution.KaImplicitReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.KaReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.KaSmartCastedReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.KaSuccessCallInfo
import org.jetbrains.kotlin.analysis.api.resolution.KaVariableAccessCall
import org.jetbrains.kotlin.analysis.api.resolution.symbol as calledSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaCallableSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaClassKind
import org.jetbrains.kotlin.analysis.api.symbols.KaClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaLocalVariableSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaValueParameterSymbol
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.*

enum class AccessorKind { GETTER, SETTER }

data class Selection(
    val test: KtExpression,
    val matched: KtExpression,
    val unmatched: KtExpression,
    val otherTest: KtExpression? = null,
)

fun KtExpression?.unwrapped(): KtExpression? = KtPsiUtil.deparenthesize(this)

fun KtWhenEntry.testExpression(): KtExpression? =
    (conditions.singleOrNull() as? KtWhenConditionWithExpression)?.expression.unwrapped()

fun trivia(element: PsiElement?): Boolean =
    element is PsiWhiteSpace || element is PsiComment || element?.node?.elementType == KtTokens.SEMICOLON

fun KtExpression?.directReturnValue(): KtExpression? =
    (branchValue() as? KtReturnExpression)?.takeIf { it.getTargetLabel() == null }?.returnedExpression

fun KtExpression.selection(): Selection? {
    when (this) {
        is KtIfExpression -> {
            val test = condition ?: return null
            val matched = then ?: return null
            val unmatched = `else`
            if (unmatched != null) {
                val matchedReturn = matched.directReturnValue()
                val unmatchedReturn = unmatched.directReturnValue()
                return if (matchedReturn != null && unmatchedReturn != null) {
                    Selection(test, matchedReturn, unmatchedReturn)
                } else Selection(test, matched, unmatched)
            }
            if (parent !is KtBlockExpression) return null
            val matchedReturn = matched.directReturnValue() ?: return null
            var next = nextSibling
            while (trivia(next)) next = next.nextSibling
            val fallback = (next as? KtReturnExpression).directReturnValue() ?: return null
            return Selection(test, matchedReturn, fallback)
        }
        is KtWhenExpression -> {
            val alternatives = entries.takeIf { it.size in 2..3 } ?: return null
            val (first, second) = alternatives
            if (first.guard != null || second.guard != null) return null
            val firstTest = first.testExpression() ?: return null
            val firstResult = first.expression ?: return null
            val secondResult = second.expression ?: return null
            val subject = subjectExpression
            if (alternatives.size == 3) {
                if (subject != null || !alternatives[2].isElse) return null
                val secondTest = second.testExpression() ?: return null
                return Selection(firstTest, firstResult, secondResult, secondTest)
            }
            if (subject == null) return if (second.isElse) Selection(firstTest, firstResult, secondResult) else null
            val firstValue = (firstTest as? KtConstantExpression)?.text ?: return null
            val secondValue = (second.testExpression() as? KtConstantExpression)?.text
            return when {
                firstValue == "true" && (second.isElse || secondValue == "false") -> Selection(subject, firstResult, secondResult)
                firstValue == "false" && (second.isElse || secondValue == "true") -> Selection(subject, secondResult, firstResult)
                else -> null
            }
        }
        else -> return null
    }
}

fun precedingFlag(branch: KtExpression, use: KtNameReferenceExpression): KtProperty? {
    var statement = branch
    while (true) {
        val parent = statement.parent
        statement = when {
            parent is KtParenthesizedExpression -> parent
            parent is KtQualifiedExpression && parent.receiverExpression == statement -> parent
            parent is KtReturnExpression && parent.returnedExpression == statement -> parent
            else -> break
        }
    }
    if (statement.parent !is KtBlockExpression) return null
    var previous = statement.prevSibling
    while (trivia(previous)) {
        previous = previous.prevSibling
    }
    return (previous as? KtProperty)?.takeIf { !it.isVar && it.name == use.getReferencedName() }
}

fun KtExpression?.branchValue(): KtExpression? = when (val expression = unwrapped()) {
    is KtBlockExpression -> expression.statements.singleOrNull().unwrapped()
    else -> expression
}

fun KtExpression?.memberName(): String? = when (this) {
    is KtNameReferenceExpression -> getReferencedName()
    is KtCallExpression -> if (valueArguments.isEmpty() && lambdaArguments.isEmpty()) {
        (calleeExpression as? KtNameReferenceExpression)?.getReferencedName()
    } else null
    else -> null
}

val accessorSuffix = Regex("(?:Accessor|Candidate|Declaration|Function|Method|Symbol)*+")
val accessorPrefix = Regex("<?(get|set|is)(?:[-_].*)?", RegexOption.IGNORE_CASE)

fun memberSuffix(name: String, kind: AccessorKind): String? {
    val stem = if (kind == AccessorKind.GETTER) "getter" else "setter"
    val base = if (name.startsWith("get") && name.getOrNull(3)?.isUpperCase() == true) {
        name.drop(3).replaceFirstChar { it.lowercaseChar() }
    } else name
    if (!base.startsWith(stem)) return null
    return base.drop(stem.length).takeIf { accessorSuffix.matches(it) }
}

data class ReceiverPair(val dispatch: ReadPath?, val extension: ReadPath?)

data class ReadPath(val symbol: KaSymbol, val receivers: ReceiverPair? = null, val lookupKey: KaSymbol? = null)

val receiverDepthLimit = 12
val projectionDepthLimit = 12

fun KaSession.successfulMember(expression: KtExpression?): KaCallableMemberCall<*, *>? {
    val call = (expression?.resolveToCall() as? KaSuccessCallInfo)?.call
    return when (expression) {
        is KtNameReferenceExpression -> call as? KaVariableAccessCall
        is KtCallExpression -> call as? KaFunctionCall<*>
        else -> null
    }
}

fun KaSession.mapLookupPath(call: KtCallExpression, depth: Int): ReadPath? {
    val callee = call.calleeExpression as? KtNameReferenceExpression ?: return null
    if (callee.getReferencedName() != "getValue" || call.valueArguments.size != 1) return null
    val argument = call.valueArguments.single().getArgumentExpression().unwrapped() as? KtNameReferenceExpression ?: return null
    val resolved = successfulMember(call) as? KaFunctionCall<*> ?: return null
    val function = resolved.calledSymbol
    if (function.callableId?.asSingleFqName()?.asString() != "kotlin.collections.getValue") return null
    if (resolved.valueArgumentMapping.values.singleOrNull()?.symbol?.name?.asString() != "key") return null
    val key = argument.mainReference.resolveToSymbol() ?: return null
    when (key) {
        is KaValueParameterSymbol -> Unit
        is KaLocalVariableSymbol -> if (!key.isVal || (key.psi as? KtProperty)?.hasDelegate() != false) return null
        else -> return null
    }
    val receivers = receiverPair(resolved, depth) ?: return null
    if (receivers.extension == null) return null
    return ReadPath(function, receivers, key)
}

fun KaSession.readPath(expression: KtExpression?, depth: Int): ReadPath? {
    if (depth == 0) return null
    return when (val value = expression.unwrapped()) {
        is KtThisExpression -> {
            val target = value.instanceReference.mainReference.resolveToSymbol() ?: return null
            ReadPath((target as? KaCallableSymbol)?.receiverParameter ?: target)
        }
        is KtCallExpression -> mapLookupPath(value, depth)
        is KtNameReferenceExpression, is KtQualifiedExpression -> {
            val selector = (value as? KtQualifiedExpression)?.selectorExpression ?: value
            if (selector is KtCallExpression) return mapLookupPath(selector, depth)
            val name = selector as? KtNameReferenceExpression ?: return null
            val access = successfulMember(name)
            if (access != null) {
                val receivers = receiverPair(access, depth) ?: return null
                ReadPath(access.calledSymbol, receivers.takeIf { it.dispatch != null || it.extension != null })
            } else {
                val symbol = name.mainReference.resolveToSymbol() as? KaClassSymbol ?: return null
                if (symbol.classKind != KaClassKind.OBJECT && symbol.classKind != KaClassKind.COMPANION_OBJECT) return null
                ReadPath(symbol)
            }
        }
        else -> null
    }
}

fun KaSession.receiverPath(receiver: KaReceiverValue, depth: Int): ReadPath? {
    if (depth == 0) return null
    return when (receiver) {
        is KaImplicitReceiverValue -> ReadPath(receiver.symbol)
        is KaExplicitReceiverValue -> readPath(receiver.expression, depth)
        is KaSmartCastedReceiverValue -> receiverPath(receiver.original, depth - 1)
        else -> null
    }
}

fun KaSession.receiverPair(access: KaCallableMemberCall<*, *>, depth: Int): ReceiverPair? {
    val dispatch = access.partiallyAppliedSymbol.dispatchReceiver
    val extension = access.partiallyAppliedSymbol.extensionReceiver
    return ReceiverPair(
        if (dispatch == null) null else receiverPath(dispatch, depth - 1) ?: return null,
        if (extension == null) null else receiverPath(extension, depth - 1) ?: return null,
    )
}

data class MemberPair(val left: KtExpression, val right: KtExpression)

data class AccessorPair(val kind: AccessorKind, val members: MemberPair, val projections: List<MemberPair>)

fun accessorPair(matched: KtExpression, unmatched: KtExpression): AccessorPair? {
    var left = matched.branchValue()
    var right = unmatched.branchValue()
    val projections = mutableListOf<MemberPair>()
    repeat(projectionDepthLimit) {
        val leftQualified = left as? KtQualifiedExpression
        val rightQualified = right as? KtQualifiedExpression
        val leftMember = leftQualified?.selectorExpression ?: left ?: return null
        val rightMember = rightQualified?.selectorExpression ?: right ?: return null
        val leftName = leftMember.memberName() ?: return null
        val rightName = rightMember.memberName() ?: return null
        val members = MemberPair(leftMember, rightMember)
        if (leftName != rightName) {
            val getterSuffix = memberSuffix(leftName, AccessorKind.GETTER)
            val kind = if (getterSuffix != null) AccessorKind.GETTER else AccessorKind.SETTER
            val opposite = if (kind == AccessorKind.GETTER) AccessorKind.SETTER else AccessorKind.GETTER
            val suffix = getterSuffix ?: memberSuffix(leftName, kind) ?: return null
            if (suffix != memberSuffix(rightName, opposite)) return null
            return AccessorPair(kind, members, projections)
        }
        if (leftQualified == null || rightQualified == null) return null
        projections.add(members)
        left = leftQualified.receiverExpression.unwrapped()
        right = rightQualified.receiverExpression.unwrapped()
    }
    return null
}

fun KaSession.resolvesPair(pair: AccessorPair): Boolean {
    for ((left, right) in pair.projections) {
        val symbol = successfulMember(left)?.calledSymbol ?: return false
        if (symbol != successfulMember(right)?.calledSymbol) return false
    }
    val leftAccess = successfulMember(pair.members.left) ?: return false
    val rightAccess = successfulMember(pair.members.right) ?: return false
    val receivers = receiverPair(leftAccess, receiverDepthLimit) ?: return false
    return (receivers.dispatch != null || receivers.extension != null) &&
        receivers == receiverPair(rightAccess, receiverDepthLimit)
}

data class PrefixTest(
    val predicate: KtExpression,
    val call: KtCallExpression,
    val nameValue: KtExpression,
    val nameRef: KtNameReferenceExpression,
    val isNegated: Boolean,
    val flagUse: KtNameReferenceExpression?,
    val flag: KtProperty?,
)

fun prefixTest(branch: KtExpression, expression: KtExpression): PrefixTest? {
    val test = expression.unwrapped()
    val flagUse = test as? KtNameReferenceExpression
    val flag = flagUse?.let { precedingFlag(branch, it) }
    val predicate = (if (flagUse != null) flag?.initializer.unwrapped() else test) ?: return null
    val negation = (predicate as? KtPrefixExpression)?.takeIf { it.operationToken == KtTokens.EXCL }
    val qualified = (if (negation != null) negation.baseExpression.unwrapped() else predicate) as? KtQualifiedExpression ?: return null
    val call = qualified.selectorExpression as? KtCallExpression ?: return null
    if ((call.calleeExpression as? KtNameReferenceExpression)?.getReferencedName() != "startsWith") return null
    val nameValue = qualified.receiverExpression.unwrapped() ?: return null
    val nameRef = ((nameValue as? KtQualifiedExpression)?.selectorExpression ?: nameValue) as? KtNameReferenceExpression ?: return null
    val name = nameRef.getReferencedName()
    if (name != "name" && !name.endsWith("Name")) return null
    return PrefixTest(predicate, call, nameValue, nameRef, negation != null, flagUse, flag)
}

fun KaSession.accessorKind(test: PrefixTest): AccessorKind? {
    if (test.flagUse != null && test.flagUse.mainReference.resolveToSymbol()?.psi != test.flag) return null
    if (test.nameRef.mainReference.resolveToSymbol() == null) return null
    val resolved = successfulMember(test.call) as? KaFunctionCall<*> ?: return null
    if (resolved.calledSymbol.callableId?.asSingleFqName()?.asString() != "kotlin.text.startsWith") return null
    val args = resolved.valueArgumentMapping
    val offset = args.entries.firstOrNull { it.value.symbol.name.asString() == "startIndex" }?.key
    if (offset != null && offset.evaluate()?.value != 0) return null
    val prefix = args.entries.firstOrNull { it.value.symbol.name.asString() == "prefix" }?.key?.evaluate()?.value as? String ?: return null
    val marker = accessorPrefix.matchEntire(prefix)?.groupValues?.get(1) ?: return null
    return if (marker.lowercase() != "set") AccessorKind.GETTER else AccessorKind.SETTER
}

val accessorInspection = localInspection { psiFile, inspection ->
    if (psiFile !is KtFile) return@localInspection
    val reported = mutableSetOf<KtExpression>()
    for (branch in psiFile.descendantsOfType<KtExpression>()) {
        if (branch !is KtIfExpression && branch !is KtWhenExpression) continue
        ProgressManager.checkCanceled()
        val selection = branch.selection() ?: continue
        val test = prefixTest(branch, selection.test) ?: continue
        val otherTest = if (selection.otherTest != null) prefixTest(branch, selection.otherTest) ?: continue else null
        if (test.predicate in reported) continue
        val pair = accessorPair(selection.matched, selection.unmatched) ?: continue
        val isAccessorSelection = analyze(branch) {
            val marker = accessorKind(test) ?: return@analyze false
            val opposite = if (marker == AccessorKind.GETTER) AccessorKind.SETTER else AccessorKind.GETTER
            if (otherTest != null) {
                if (test.isNegated || otherTest.isNegated || accessorKind(otherTest) != opposite) return@analyze false
                val namePath = readPath(test.nameValue, receiverDepthLimit) ?: return@analyze false
                if (namePath != readPath(otherTest.nameValue, receiverDepthLimit)) return@analyze false
            }
            val kind = if (test.isNegated) opposite else marker
            pair.kind == kind && resolvesPair(pair)
        }
        if (isAccessorSelection && reported.add(test.predicate)) {
            inspection.registerProblem(test.predicate, "Getter or setter is selected by a name prefix; match the requested accessor signature instead")
        }
    }
}

listOf(
    InspectionKts(
        id = "accessor-resolution-relies-on-name-prefix",
        name = "Accessor selection by name prefix",
        htmlDescription = """
            <html><body>
            Reports branches that use an accessor name prefix to select between a getter and a setter on matching receiver paths,
            including standard map lookups on the same map receiver with the same immutable key reference.
            When resolving a requested accessor, match its full signature against the candidates rather than using a naming convention.
            </body></html>
        """.trimIndent(),
        localTool = accessorInspection,
        language = "kotlin",
        level = HighlightDisplayLevel.WARNING,
    ),
)
