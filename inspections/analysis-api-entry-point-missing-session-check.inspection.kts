import com.intellij.openapi.progress.ProgressManager
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotationValue
import org.jetbrains.kotlin.analysis.api.resolution.KaExplicitReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.KaFunctionCall
import org.jetbrains.kotlin.analysis.api.resolution.KaImplicitReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.KaReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.KaSmartCastedReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.KaSuccessCallInfo
import org.jetbrains.kotlin.analysis.api.resolution.KaVariableAccessCall
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaCallableSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedFunctionSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbolVisibility
import org.jetbrains.kotlin.analysis.api.symbols.containingDeclaration
import org.jetbrains.kotlin.analysis.api.types.isSubtypeOf
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.*

val apiPackage = "org.jetbrains.kotlin.analysis.api"
val lifetimePackage = "$apiPackage.lifetime"
val lifetimeOwner = ClassId.topLevel(FqName("$lifetimePackage.KaLifetimeOwner"))
val lifetimeToken = ClassId.topLevel(FqName("$lifetimePackage.KaLifetimeToken"))
val sessionClass = ClassId.topLevel(FqName("$apiPackage.KaSession"))
val firBoundOwner = ClassId.topLevel(FqName("$apiPackage.fir.KaFirSessionBoundOwner"))
val firComponentsPackage = "$apiPackage.fir.components"
val firSessionComponent = ClassId.topLevel(FqName("$firComponentsPackage.KaFirSessionComponent"))
val baseSessionComponent = ClassId.topLevel(FqName("$apiPackage.impl.base.components.KaBaseSessionComponent"))
val subclassOptIn = ClassId.topLevel(FqName("kotlin.SubclassOptInRequired"))
val implementationDetail = ClassId.topLevel(FqName("$apiPackage.KaImplementationDetail"))
val guardNames = setOf(
    "assertIsValidAndAccessible", "withValidityAssertion", "withPsiValidityAssertion",
    "entryPointImplementation", "assertIsValid", "assertIsAccessible",
)

enum class Guard { NONE, UNKNOWN, BOTH, VALID, ACCESSIBLE }

fun KtExpression.headCall(): KtCallExpression? = when (val expression = KtPsiUtil.deparenthesize(this)) {
    is KtReturnExpression -> expression.returnedExpression?.headCall()
    is KtDotQualifiedExpression -> expression.selectorExpression as? KtCallExpression
    is KtCallExpression -> expression
    else -> null
}

fun KtCallExpression.calleeName(): String? = (calleeExpression as? KtNameReferenceExpression)?.getReferencedName()

fun KaSession.isReceiver(receiver: KaReceiverValue?, expected: KaSymbol): Boolean? = when (receiver) {
    is KaImplicitReceiverValue -> receiver.symbol == expected
    is KaSmartCastedReceiverValue -> isReceiver(receiver.original, expected)
    is KaExplicitReceiverValue -> {
        val self = KtPsiUtil.deparenthesize(receiver.expression) as? KtThisExpression
        if (receiver.isSafeNavigation || self == null) false
        else self.instanceReference.mainReference.resolveToSymbol()?.let { it == expected }
    }
    else -> false
}

fun propertySelector(receiver: KaReceiverValue?, name: String): KtNameReferenceExpression? {
    val explicit = receiver as? KaExplicitReceiverValue ?: return null
    if (explicit.isSafeNavigation) return null
    val expression = KtPsiUtil.deparenthesize(explicit.expression)
    val selector = (expression as? KtDotQualifiedExpression)?.selectorExpression ?: expression
    return (selector as? KtNameReferenceExpression)?.takeIf { it.getReferencedName() == name }
}

fun KaSession.isOwnSession(receiver: KaReceiverValue?, expected: KaSymbol, requireSharedToken: Boolean): Boolean? {
    val selector = propertySelector(receiver, "analysisSession") ?: return false
    val call = (selector.resolveToCall() as? KaSuccessCallInfo)?.call as? KaVariableAccessCall ?: return null
    val isSelf = isReceiver(call.dispatchReceiver, expected) ?: return null
    if (!isSelf) return false
    val symbol = call.symbol
    if (!symbol.returnType.isSubtypeOf(sessionClass)) return false
    return (sequenceOf(symbol) + symbol.allOverriddenSymbols).any {
        val owner = it.callableId?.classId
        owner == firSessionComponent || !requireSharedToken && (owner == firBoundOwner || owner == baseSessionComponent)
    }
}

fun KaSession.isOwnLifetime(receiver: KaReceiverValue?, expected: KaSymbol, requireToken: Boolean): Boolean? {
    if (!requireToken) {
        val isSelf = isReceiver(receiver, expected) ?: return null
        return if (isSelf) true else isOwnSession(receiver, expected, requireSharedToken = false)
    }
    val selector = propertySelector(receiver, "token") ?: return false
    val call = (selector.resolveToCall() as? KaSuccessCallInfo)?.call as? KaVariableAccessCall ?: return null
    val symbol = call.symbol
    if ((sequenceOf(symbol) + symbol.allOverriddenSymbols).none { it.callableId?.classId == lifetimeOwner }) return false
    val isSelf = isReceiver(call.dispatchReceiver, expected) ?: return null
    return if (isSelf) true else isOwnSession(call.dispatchReceiver, expected, requireSharedToken = true)
}

fun KaSession.directGuard(call: KaFunctionCall<*>, expected: KaSymbol): Guard {
    val symbol = call.symbol as? KaNamedFunctionSymbol ?: return Guard.NONE
    val id = symbol.callableId ?: return Guard.NONE
    if (id.classId != null) return Guard.NONE
    val name = id.callableName.asString()
    val receiver = call.extensionReceiver
    val pkg = id.packageName.asString()
    if (name == "withPsiValidityAssertion" && pkg == firComponentsPackage) {
        val parameter = symbol.contextParameters.singleOrNull() ?: return Guard.NONE
        if (!parameter.returnType.isSubtypeOf(firSessionComponent)) return Guard.NONE
        val component = call.contextArguments.singleOrNull() ?: return Guard.UNKNOWN
        val isSelf = isReceiver(component, expected) ?: return Guard.UNKNOWN
        return if (isSelf) Guard.BOTH else Guard.NONE
    }
    val receiverType = symbol.receiverParameter?.returnType ?: return Guard.NONE
    if (name == "entryPointImplementation" && pkg == "$apiPackage.fir" && receiverType.isSubtypeOf(firBoundOwner)) {
        val isSelf = isReceiver(receiver, expected) ?: return Guard.UNKNOWN
        return if (isSelf) Guard.BOTH else Guard.NONE
    }
    if (pkg != lifetimePackage) return Guard.NONE
    val tokenExtension = receiverType.isSubtypeOf(lifetimeToken)
    if (!tokenExtension && !receiverType.isSubtypeOf(lifetimeOwner)) return Guard.NONE
    val checksOwnLifetime = isOwnLifetime(receiver, expected, tokenExtension) ?: return Guard.UNKNOWN
    if (!checksOwnLifetime) return Guard.NONE
    return when (name) {
        "assertIsValidAndAccessible", "withValidityAssertion" -> Guard.BOTH
        "assertIsValid" -> Guard.VALID
        "assertIsAccessible" -> Guard.ACCESSIBLE
        else -> Guard.NONE
    }
}

fun KaSession.overridesApiEndpoint(symbol: KaCallableSymbol): Boolean {
    val name = symbol.callableId?.callableName?.asString() ?: return false
    if (name in setOf("token", "analysisSession", "analysisSessionProvider")) return false
    return symbol.allOverriddenSymbols.any { overridden ->
        val id = overridden.callableId ?: return@any false
        val pkg = id.packageName.asString()
        if (id.classId == null || pkg != apiPackage && !pkg.startsWith("$apiPackage.")) return@any false
        if (pkg == lifetimePackage || pkg.startsWith("$lifetimePackage.")) return@any false
        val implementationPackage = pkg == "$apiPackage.fir" || pkg.startsWith("$apiPackage.fir.") ||
            pkg == "$apiPackage.impl" || pkg.startsWith("$apiPackage.impl.")
        if (!implementationPackage) return@any true
        val contract = overridden.containingDeclaration ?: return@any false
        if (overridden.visibility == KaSymbolVisibility.PUBLIC && contract.visibility == KaSymbolVisibility.PUBLIC) return@any true
        contract.annotations.any { annotation ->
            annotation.classId == subclassOptIn && annotation.arguments.any { argument ->
                val markers = (argument.expression as? KaAnnotationValue.ArrayValue)?.values ?: listOf(argument.expression)
                markers.any { (it as? KaAnnotationValue.ClassLiteralValue)?.classId == implementationDetail }
            }
        }
    }
}

val missingCheck = localInspection { file, inspection ->
    val ktFile = file as? KtFile ?: return@localInspection
    val pkg = ktFile.packageFqName.asString()
    if (!pkg.startsWith("$apiPackage.")) return@localInspection
    val guardedCalleeNames = guardNames + ktFile.importDirectives.mapNotNull {
        it.aliasName?.takeIf { _ -> it.importedFqName?.shortName()?.asString() in guardNames }
    }
    val localWrappers = mutableMapOf<KtNamedFunction, Guard>()
    ktFile.descendantsOfType<KtClassOrObject>().forEach ownerLoop@{ owner ->
        ProgressManager.checkCanceled()
        val candidates = owner.declarations.filterIsInstance<KtNamedDeclaration>().filter {
            it.hasModifier(KtTokens.OVERRIDE_KEYWORD) && !it.hasModifier(KtTokens.PRIVATE_KEYWORD) &&
                !it.hasModifier(KtTokens.PROTECTED_KEYWORD) && when (it) {
                    is KtNamedFunction -> it.hasBody()
                    is KtProperty -> it.accessors.any { accessor -> accessor.hasBody() }
                    else -> false
                }
        }
        if (candidates.isEmpty()) return@ownerLoop
        analyze(owner) {
            val current = owner.symbol as? KaClassSymbol ?: return@analyze
            if (current.superTypes.none { it.isSubtypeOf(lifetimeOwner) || it.isSubtypeOf(firBoundOwner) }) return@analyze
            fun guardAt(statement: KtExpression): Guard {
                val call = statement.headCall() ?: return Guard.NONE
                if (call.calleeName() !in guardedCalleeNames) return Guard.NONE
                val resolved = (call.resolveToCall() as? KaSuccessCallInfo)?.call as? KaFunctionCall<*> ?: return Guard.UNKNOWN
                val direct = directGuard(resolved, current)
                if (direct != Guard.NONE) return direct
                if (resolved.symbol.callableId?.callableName?.asString() != "entryPointImplementation") return Guard.NONE
                val isSelf = isReceiver(resolved.extensionReceiver, current) ?: return Guard.UNKNOWN
                if (!isSelf) return Guard.NONE
                val helper = resolved.symbol.psi as? KtNamedFunction ?: return Guard.NONE
                if (helper.containingFile != file) return Guard.NONE
                return localWrappers.getOrPut(helper) {
                    val first = (helper.bodyExpression as? KtBlockExpression)?.statements?.firstOrNull()?.headCall()
                        ?: return@getOrPut Guard.NONE
                    if (first.calleeName() !in guardedCalleeNames) return@getOrPut Guard.NONE
                    val helperSymbol = helper.symbol as? KaNamedFunctionSymbol ?: return@getOrPut Guard.UNKNOWN
                    val helperReceiver = helperSymbol.receiverParameter ?: return@getOrPut Guard.NONE
                    val assertion = (first.resolveToCall() as? KaSuccessCallInfo)?.call as? KaFunctionCall<*> ?: return@getOrPut Guard.UNKNOWN
                    directGuard(assertion, helperReceiver)
                }
            }
            fun missing(body: KtExpression): Boolean {
                val guards = ((body as? KtBlockExpression)?.statements ?: listOf(body)).map(::guardAt)
                return Guard.BOTH !in guards && Guard.UNKNOWN !in guards &&
                    !(Guard.VALID in guards && Guard.ACCESSIBLE in guards)
            }
            for (candidate in candidates) {
                ProgressManager.checkCanceled()
                val symbol = candidate.symbol as? KaCallableSymbol ?: continue
                if (!overridesApiEndpoint(symbol)) continue
                val message = "Analysis API entry point has no direct validity and accessibility check for its lifetime"
                when (candidate) {
                    is KtNamedFunction -> {
                        val body = candidate.bodyExpression ?: continue
                        val target = candidate.nameIdentifier ?: continue
                        if (missing(body)) inspection.registerProblem(target, message)
                    }
                    is KtProperty -> for (accessor in candidate.accessors) {
                        if (accessor.hasModifier(KtTokens.PRIVATE_KEYWORD) || accessor.hasModifier(KtTokens.PROTECTED_KEYWORD)) continue
                        val body = accessor.bodyExpression ?: continue
                        if (missing(body)) inspection.registerProblem(accessor.namePlaceholder, message)
                    }
                }
            }
        }
    }
}

listOf(InspectionKts(
    id = "analysis-api-entry-point-missing-session-check",
    language = "kotlin",
    name = "Analysis API entry point missing a direct lifetime check",
    htmlDescription = """
        <html><body>
        Reports explicit implementations of Analysis API functions and property accessors on lifetime-bound receivers
        that do not directly check the receiver's validity and accessibility in the body.
        Protect the implementation with <code>withValidityAssertion</code>, <code>entryPointImplementation</code>
        where available, or an explicit assertion of the same lifetime.
        </body></html>
    """.trimIndent(),
    level = HighlightDisplayLevel.WARNING,
    localTool = missingCheck,
))
