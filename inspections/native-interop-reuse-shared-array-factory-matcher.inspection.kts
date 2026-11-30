import com.intellij.psi.PsiComment
import com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.*

private val ir = "org.jetbrains.kotlin.ir"
private val commonIr = "org.jetbrains.kotlin.backend.common.ir"
private val nativeBackend = "org.jetbrains.kotlin.backend.konan"

private fun KtExpression?.unwrapped(): KtExpression? = this?.let { KtPsiUtil.deparenthesize(it) }

private fun KtExpression?.nameReference(): KtNameReferenceExpression? = when (val expression = unwrapped()) {
    is KtNameReferenceExpression -> expression
    is KtDotQualifiedExpression -> expression.selectorExpression as? KtNameReferenceExpression
    else -> null
}

private fun KtNameReferenceExpression.declaration() = mainReference.resolve()

private fun KtExpression?.hasProperty(name: String, vararg declarations: String): Boolean {
    val reference = nameReference() ?: return false
    if (reference.getReferencedName() != name) return false
    return (reference.declaration() as? KtNamedDeclaration)?.fqName?.asString() in declarations
}

private fun KtTypeReference?.isType(fqName: String): Boolean {
    val reference = (this?.typeElement as? KtUserType)?.referenceExpression ?: return false
    return (reference.mainReference.resolve() as? KtNamedDeclaration)?.fqName?.asString() == fqName
}

private fun KtExpression?.receiver(): KtExpression? = (unwrapped() as? KtDotQualifiedExpression)?.receiverExpression

private fun KtExpression?.hasImplicitOrThisReceiver(): Boolean = receiver().unwrapped().let {
    it == null || it is KtThisExpression && it.getLabelName() == null
}

private fun KtExpression?.terms(token: com.intellij.psi.tree.IElementType): Sequence<KtExpression> = sequence {
    val pending = ArrayDeque<KtExpression>()
    unwrapped()?.let(pending::addLast)
    while (pending.isNotEmpty()) {
        val expression = pending.removeLast()
        if (expression is KtBinaryExpression && expression.operationToken == token) {
            expression.right.unwrapped()?.let(pending::addLast)
            expression.left.unwrapped()?.let(pending::addLast)
        } else {
            yield(expression)
        }
    }
}

private fun KtExpression?.equality(): KtBinaryExpression? = (unwrapped() as? KtBinaryExpression)?.takeIf {
    it.operationToken == KtTokens.EQEQ || it.operationToken == KtTokens.EQEQEQ
}

private fun KtBinaryExpression.orient(acceptLeft: (KtExpression?) -> Boolean): Pair<KtExpression?, KtExpression?>? = when {
    acceptLeft(left) -> left to right
    acceptLeft(right) -> right to left
    else -> null
}

private fun KtExpression?.bareDeclaration() = (unwrapped() as? KtNameReferenceExpression)?.declaration()

private fun KtExpression?.refersTo(parameter: KtParameter): Boolean = bareDeclaration() == parameter

private fun KtExpression?.isSymbolOwner(): Boolean =
    hasProperty("owner", "$ir.symbols.IrBindableSymbol.owner", "$ir.symbols.IrSymbol.owner")

private fun KtExpression?.isCallSymbol(): Boolean =
    hasProperty("symbol", "$ir.expressions.IrMemberAccessExpression.symbol", "$ir.expressions.IrCall.symbol")

private fun KtExpression?.isIrParent(): Boolean =
    hasProperty("parent", "$ir.declarations.IrDeclaration.parent", "$ir.declarations.IrDeclarationBase.parent")

private fun KtExpression?.isClassOwner(parameter: KtParameter, usesBuiltIns: Boolean): Boolean {
    if (!isSymbolOwner()) return false
    val classSymbol = receiver()
    return if (usesBuiltIns) {
        classSymbol.hasProperty("arrayClass", "$ir.IrBuiltIns.arrayClass") && classSymbol.receiver().refersTo(parameter)
    } else {
        classSymbol.refersTo(parameter)
    }
}

private fun KtExpression?.isArrayOfSymbolCheck(parameter: KtParameter): Boolean {
    val (callSymbol, builtInSymbol) = equality()?.orient { it.isCallSymbol() } ?: return false
    return callSymbol.hasImplicitOrThisReceiver() && builtInSymbol.hasProperty("arrayOf", "$ir.IrBuiltIns.arrayOf") &&
            builtInSymbol.receiver().refersTo(parameter)
}

private fun KtExpression?.isCurrentCallOwner(): Boolean =
    isFunctionSymbolOwner() && receiver().isCallSymbol() && receiver().hasImplicitOrThisReceiver()

private fun KtNameReferenceExpression.resolvesToProperty(vararg declarations: String): Boolean? {
    val targets = mainReference.multiResolve(false)
    if (targets.isEmpty() || targets.any { !it.isValidResult || it.element == null }) return null
    val matches = targets.count { (it.element as? KtNamedDeclaration)?.fqName?.asString() in declarations }
    return when (matches) {
        0 -> false
        targets.size -> true
        else -> null
    }
}

private fun KtNameReferenceExpression.resolvesToFunctionSymbolOwner(): Boolean? = resolvesToProperty(
    "$ir.symbols.IrFunctionSymbol.owner", "$ir.symbols.IrReturnTargetSymbol.owner",
    "$ir.symbols.IrBindableSymbol.owner", "$ir.symbols.IrSymbol.owner",
)

private fun KtExpression?.isFunctionSymbolOwner(): Boolean =
    nameReference()?.takeIf { it.getReferencedName() == "owner" }?.resolvesToFunctionSymbolOwner() == true

private fun KtExpression?.arrayDotOfIdentity(
    parameter: KtParameter,
    usesBuiltIns: Boolean,
    rejectedParent: KtBinaryExpression? = null,
): KtBinaryExpression? {
    val guardOperands = rejectedParent?.orient { it.isIrParent() }
    var parentAccess = guardOperands?.first?.takeIf { guardOperands.second.isClassOwner(parameter, usesBuiltIns) }
    var identity = rejectedParent?.takeIf { parentAccess != null }
    var nameAccess: KtExpression? = null
    for (term in terms(KtTokens.ANDAND)) {
        val comparison = term.equality() ?: continue
        val (property, otherSide) = comparison.orient {
            it.isIrParent() || it.hasProperty("name", "$ir.declarations.IrDeclarationWithName.name")
        } ?: continue
        when {
            property.nameReference()?.getReferencedName() == "parent" && otherSide.isClassOwner(parameter, usesBuiltIns) -> {
                identity = comparison
                parentAccess = property
            }
            property.nameReference()?.getReferencedName() == "name" &&
                    otherSide.hasProperty("OF", "org.jetbrains.kotlin.util.OperatorNameConventions.OF") -> nameAccess = property
        }
    }
    if (nameAccess == null || parentAccess == null) return null
    if (!usesBuiltIns) {
        return identity?.takeIf { parentAccess.hasImplicitOrThisReceiver() && nameAccess.hasImplicitOrThisReceiver() }
    }
    val parentReceiver = parentAccess.receiver()
    val nameReceiver = nameAccess.receiver()
    val declaration = parentReceiver.bareDeclaration()
    return identity?.takeIf {
        if (declaration != null) declaration == nameReceiver.bareDeclaration()
        else parentReceiver.isCurrentCallOwner() && nameReceiver.isCurrentCallOwner()
    }
}

private fun KtExpression?.singleBranchExpression(): KtExpression? = when (val expression = unwrapped()) {
    is KtBlockExpression -> expression.statements.singleOrNull().unwrapped()
    else -> expression
}

private fun KtIfExpression?.returnsBooleanOnThen(value: String): Boolean {
    if (this == null || `else` != null) return false
    val thenReturn = then.singleBranchExpression() as? KtReturnExpression ?: return false
    val returned = thenReturn.returnedExpression.unwrapped() as? KtConstantExpression ?: return false
    return thenReturn.getLabelName() == null && returned.text == value
}

private fun KtNamedFunction.returnedExpression(): KtExpression? = when (val body = bodyExpression) {
    is KtBlockExpression -> (body.statements.lastOrNull() as? KtReturnExpression)?.returnedExpression
    else -> body
}

private fun KtNamedFunction.commonArrayDotOfIdentity(parameter: KtParameter): KtBinaryExpression? {
    val returned = returnedExpression()
    val statements = (bodyExpression as? KtBlockExpression)?.statements
    val guard = if (statements?.size == 2) statements.first() as? KtIfExpression else null
    val rejectedParent = if (guard.returnsBooleanOnThen("false")) {
        (guard?.condition.unwrapped() as? KtBinaryExpression)?.takeIf {
            it.operationToken == KtTokens.EXCLEQ || it.operationToken == KtTokens.EXCLEQEQEQ
        }
    } else null
    return returned.arrayDotOfIdentity(parameter, usesBuiltIns = false, rejectedParent)
}

private fun KtNamedFunction.isReferenceArrayFactoryHelper(): Boolean {
    val parameter = valueParameters.singleOrNull() ?: return false
    if (!receiverTypeReference.isType("$ir.expressions.IrCall")) return false
    if (!parameter.typeReference.isType("$ir.IrBuiltIns")) return false
    val earlyReturn = (bodyExpression as? KtBlockExpression)?.statements?.firstOrNull() as? KtIfExpression
    if (earlyReturn.returnsBooleanOnThen("true") && earlyReturn?.condition.isArrayOfSymbolCheck(parameter)) {
        return returnedExpression().arrayDotOfIdentity(parameter, usesBuiltIns = true) != null
    }
    val alternatives = returnedExpression().terms(KtTokens.OROR).iterator()
    if (!alternatives.hasNext()) return false
    val first = alternatives.next()
    if (!alternatives.hasNext()) return false
    val second = alternatives.next()
    if (alternatives.hasNext()) return false
    return first.isArrayOfSymbolCheck(parameter) && second.arrayDotOfIdentity(parameter, usesBuiltIns = true) != null ||
            second.isArrayOfSymbolCheck(parameter) && first.arrayDotOfIdentity(parameter, usesBuiltIns = true) != null
}

private fun KtIfExpression.enclosingCase(): KtWhenEntry? =
    (parent as? KtWhenEntry) ?: ((parent as? KtBlockExpression)?.parent as? KtWhenEntry)

private fun KtWhenEntry.positiveTypeCase(): KtWhenConditionIsPattern? =
    (conditions.singleOrNull() as? KtWhenConditionIsPattern)?.takeUnless { it.isNegated }

private fun KtIfExpression.fallbackConditional(): KtIfExpression? {
    if (`else` != null) return `else`.singleBranchExpression() as? KtIfExpression
    if (parent !is KtBlockExpression) return null
    val exit = then.singleBranchExpression() as? KtReturnExpression ?: return null
    if (exit.getLabelName() != null) return null

    var sibling = nextSibling
    while (sibling is PsiWhiteSpace || sibling is PsiComment || sibling?.node?.elementType == KtTokens.SEMICOLON) {
        sibling = sibling?.nextSibling
    }
    return sibling as? KtIfExpression
}

private fun KtIfExpression.sharedMatcherFallbackReceivers(): Set<com.intellij.psi.PsiElement>? {
    val fallback = fallbackConditional() ?: return emptySet()
    val receivers = mutableSetOf<com.intellij.psi.PsiElement>()
    for (term in fallback.condition.terms(KtTokens.ANDAND)) {
        val qualified = term as? KtDotQualifiedExpression ?: continue
        val call = qualified.selectorExpression as? KtCallExpression ?: continue
        if (call.valueArguments.isNotEmpty()) continue
        val callee = call.calleeExpression as? KtNameReferenceExpression ?: continue
        val owner = qualified.receiverExpression
        val symbol = owner.receiver()
        val ownerReference = owner.nameReference()?.takeIf { it.getReferencedName() == "owner" } ?: continue
        val symbolReference = symbol.nameReference()?.takeIf { it.getReferencedName() == "symbol" } ?: continue
        val receiver = symbol.receiver().unwrapped() as? KtNameReferenceExpression ?: continue

        val declaration = callee.declaration() ?: return null
        val function = declaration as? KtNamedFunction ?: continue
        if (function.fqName?.asString() != "$commonIr.isArrayOfOrArrayDotOf") continue

        val isOwner = ownerReference.resolvesToFunctionSymbolOwner()
        val isSymbol = symbolReference.resolvesToProperty("$ir.expressions.IrMemberAccessExpression.symbol", "$ir.expressions.IrCall.symbol")
        if (isOwner == false || isSymbol == false) continue
        if (isOwner == null || isSymbol == null) return null
        receivers += receiver.declaration() ?: return null
    }
    return receivers
}

val inspectionTool = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val filePackage = file.packageFqName.asString()
    if (filePackage == commonIr) {
        val functions = file.declarations.filterIsInstance<KtNamedFunction>()
        if (functions.none { it.name == "isArrayOfOrArrayDotOf" && it.valueParameters.isEmpty() &&
            it.receiverTypeReference.isType("$ir.declarations.IrFunction") }) return@localInspection
        for (function in functions) {
            val parameter = function.valueParameters.singleOrNull() ?: continue
            if (!function.receiverTypeReference.isType("$ir.declarations.IrFunction") ||
                !parameter.typeReference.isType("$ir.symbols.IrClassSymbol")) continue
            val comparison = function.commonArrayDotOfIdentity(parameter) ?: continue
            inspection.registerProblem(comparison,
                "This predicate matches Array.of by class identity; prefer the shared array-factory matcher where that restriction is unnecessary")
        }
    }
    if (filePackage == nativeBackend || filePackage.startsWith("$nativeBackend.")) {
        val helperMatches = mutableMapOf<KtNamedFunction, Boolean>()
        val spreadCases = mutableMapOf<KtWhenEntry, Boolean>()
        for (conditional in file.descendantsOfType<KtIfExpression>()) {
            val entry = conditional.enclosingCase() ?: continue
            val fallbackReceivers by lazy { conditional.sharedMatcherFallbackReceivers() }
            val qualifiedCalls = conditional.condition.terms(KtTokens.ANDAND).filterIsInstance<KtDotQualifiedExpression>()
            for (qualified in qualifiedCalls) {
                val call = qualified.selectorExpression as? KtCallExpression ?: continue
                if (call.valueArguments.size != 1) continue
                val callee = call.calleeExpression as? KtNameReferenceExpression ?: continue
                if (!spreadCases.getOrPut(entry) { entry.positiveTypeCase()?.typeReference.isType("$ir.expressions.IrSpreadElement") }) continue
                val helper = callee.declaration() as? KtNamedFunction ?: continue
                if (helper.containingFile != file || !helperMatches.getOrPut(helper) { helper.isReferenceArrayFactoryHelper() }) continue
                val receivers = fallbackReceivers ?: continue
                if (receivers.isNotEmpty()) {
                    val receiver = qualified.receiverExpression.bareDeclaration() ?: continue
                    if (receiver in receivers) continue
                }
                inspection.registerProblem(callee,
                    "Consider the shared IR array-factory matcher if primitive-array spreads have already been ruled out")
            }
        }
    }
}

listOf(
    InspectionKts(
        id = "native-interop-reuse-shared-array-factory-matcher",
        language = "kotlin",
        localTool = inspectionTool,
        name = "IR array-factory checks using class or symbol identity",
        htmlDescription = """
            <html><body>
            Reports class-identity checks for <code>Array.of</code> alongside the common IR array-factory helper,
            and Native IR spread checks that call a local identity-based matcher for <code>arrayOf</code> and <code>Array.of</code>.
            Skips a Native check when its <code>else</code> branch or the next guard after a direct return
            already tests the shared matcher on the same call.
            Prefer <code>isArrayOfOrArrayDotOf()</code> where primitive-array factories are also allowed or have already
            been ruled out. The common helper recognizes primitive-array factories as well, so it is not a drop-in
            replacement where the narrower contract matters.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
