import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.projectStructure.KaSourceModule
import org.jetbrains.kotlin.analysis.api.resolution.KaFunctionCall
import org.jetbrains.kotlin.analysis.api.resolution.KaImplicitReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.KaReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.KaSmartCastedReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.KaSuccessCallInfo
import org.jetbrains.kotlin.analysis.api.resolution.KaVariableAccessCall
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaClassKind
import org.jetbrains.kotlin.analysis.api.symbols.KaContextParameterSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaLocalVariableSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedFunctionSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaPropertySymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbolModality
import org.jetbrains.kotlin.analysis.api.symbols.KaValueParameterSymbol
import org.jetbrains.kotlin.analysis.api.types.KaErrorType
import org.jetbrains.kotlin.analysis.api.types.KaFlexibleType
import org.jetbrains.kotlin.config.LanguageFeature
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPsiUtil
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtSafeQualifiedExpression
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.KtStringTemplateEntryWithExpression
import org.jetbrains.kotlin.psi.KtThisExpression

fun KaSession.resolvedFunction(expression: KtExpression): KaFunctionCall<*>? =
    (expression.resolveToCall() as? KaSuccessCallInfo)?.call as? KaFunctionCall<*>

fun KaReceiverValue.isProvidedBy(parameter: KaContextParameterSymbol): Boolean {
    val receiver = if (this is KaSmartCastedReceiverValue) original else this
    return (receiver as? KaImplicitReceiverValue)?.symbol == parameter
}

fun KaSession.isStableMemberRead(symbol: KaPropertySymbol): Boolean {
    val owner = symbol.containingSymbol as? KaNamedClassSymbol ?: return false
    if (owner.classKind == KaClassKind.OBJECT || owner.classKind == KaClassKind.COMPANION_OBJECT) return false
    return symbol.isVal && (symbol.modality == KaSymbolModality.FINAL || owner.modality == KaSymbolModality.FINAL) &&
        symbol.hasBackingField && !symbol.isDelegated && symbol.dispatchReceiverType != null && symbol.receiverParameter == null &&
        symbol.contextParameters.isEmpty() && when (val declaration = symbol.psi) {
            is KtParameter -> declaration.hasValOrVar()
            is KtProperty -> declaration.getter == null && !declaration.hasDelegate()
            else -> false
        }
}

fun KaSession.isIndependentRead(
    expression: KtExpression,
    supplied: KaContextParameterSymbol?,
    requireStable: Boolean,
): Boolean? {
    var operand = KtPsiUtil.deparenthesize(expression)
    var stable = true
    while (operand != null) {
        if (operand is KtConstantExpression) return stable
        if (operand is KtThisExpression) {
            val receiver = operand.instanceReference.mainReference.resolveToSymbol() ?: return null
            return stable && receiver != supplied
        }
        val qualified = operand as? KtQualifiedExpression
        val reference = (qualified?.selectorExpression ?: operand) as? KtNameReferenceExpression ?: return null
        when (val symbol = reference.mainReference.resolveToSymbol() ?: return null) {
            is KaValueParameterSymbol -> return stable && qualified == null
            is KaContextParameterSymbol -> return stable && qualified == null && symbol != supplied
            is KaLocalVariableSymbol -> return stable && qualified == null && (!requireStable || symbol.isVal) && !symbol.isDelegated
            is KaPropertySymbol -> {
                val access = (operand.resolveToCall() as? KaSuccessCallInfo)?.call as? KaVariableAccessCall ?: return null
                if (access.symbol != symbol) return null
                if (requireStable && !isStableMemberRead(symbol)) stable = false
                if (supplied != null && (access.dispatchReceiver?.isProvidedBy(supplied) == true ||
                        access.extensionReceiver?.isProvidedBy(supplied) == true ||
                        access.contextArguments.any { it.isProvidedBy(supplied) })
                ) return false
                if (qualified == null) return stable
                val receiver = KtPsiUtil.deparenthesize(qualified.receiverExpression) ?: return null
                if (requireStable && qualified !is KtSafeQualifiedExpression) {
                    val receiverType = receiver.expressionType ?: return null
                    val upperBound = (receiverType as? KaFlexibleType)?.upperBound ?: receiverType
                    if (upperBound is KaErrorType) return null
                    if (upperBound.isNullable) stable = false
                }
                operand = receiver
            }
            else -> return null
        }
    }
    return null
}

fun KaSession.suppliedReadStability(operand: KtExpression): Boolean? {
    val type = operand.expressionType ?: return null
    if (type is KaErrorType) return null
    val qualified = operand as? KtQualifiedExpression
    val selector = qualified?.selectorExpression ?: operand
    if (selector is KtCallExpression) {
        if (resolvedFunction(operand) == null) return null
        if (qualified != null) {
            val receiver = KtPsiUtil.deparenthesize(qualified.receiverExpression) ?: return null
            val classQualifier = (receiver as? KtNameReferenceExpression)?.mainReference?.resolveToSymbol() is KaNamedClassSymbol
            if (!classQualifier && isIndependentRead(receiver, supplied = null, requireStable = false) != true) return null
        }
        if (selector.valueArguments.any { argument ->
                argument.getArgumentExpression()?.let { isIndependentRead(it, supplied = null, requireStable = false) } != true
            }
        ) return null
        return false
    }
    return isIndependentRead(operand, supplied = null, requireStable = true)
}

fun KaSession.isIndependentArgument(
    expression: KtExpression,
    supplied: KaContextParameterSymbol,
    stableContext: Boolean,
): Boolean {
    val argument = KtPsiUtil.deparenthesize(expression) ?: return false
    if (argument is KtLambdaExpression) {
        val result = argument.bodyExpression?.statements?.singleOrNull() ?: return false
        return isIndependentRead(result, supplied, requireStable = false) == true
    }
    if (stableContext && argument is KtStringTemplateExpression) {
        return argument.entries.filterIsInstance<KtStringTemplateEntryWithExpression>().all { entry ->
            entry.expression?.let { isIndependentRead(it, supplied, requireStable = false) } == true
        }
    }
    return isIndependentRead(argument, supplied, requireStable = !stableContext) == true
}

val tool = localInspection { file, inspection ->
    val kotlinFile = file as? KtFile ?: return@localInspection
    val contextNames = kotlinFile.importDirectives.mapNotNull { directive ->
        directive.aliasName?.takeIf { directive.importedFqName?.asString() == "kotlin.context" }
    }.toSet() + "context"

    for (wrapper in kotlinFile.descendantsOfType<KtCallExpression>()) {
        val callee = wrapper.calleeExpression as? KtNameReferenceExpression ?: continue
        if (callee.getReferencedName() !in contextNames) continue
        val arguments = wrapper.valueArgumentList?.arguments ?: continue
        val trailingLambda = wrapper.lambdaArguments.singleOrNull()?.getLambdaExpression()
        val lambda = trailingLambda ?: arguments.mapNotNull {
            KtPsiUtil.deparenthesize(it.getArgumentExpression()) as? KtLambdaExpression
        }.singleOrNull() ?: continue
        val supplied = arguments.singleOrNull { KtPsiUtil.deparenthesize(it.getArgumentExpression()) !== lambda }
            ?.getArgumentExpression()?.let(KtPsiUtil::deparenthesize) ?: continue
        when (val suppliedSelector = (supplied as? KtQualifiedExpression)?.selectorExpression ?: supplied) {
            is KtCallExpression -> if (suppliedSelector.typeArguments.isNotEmpty()) continue
            is KtConstantExpression, is KtNameReferenceExpression, is KtThisExpression -> Unit
            else -> continue
        }
        val statement = lambda.bodyExpression?.statements?.singleOrNull()?.let(KtPsiUtil::deparenthesize) ?: continue
        val qualified = statement as? KtQualifiedExpression
        val call = (qualified?.selectorExpression ?: statement) as? KtCallExpression ?: continue
        if (call.calleeExpression !is KtNameReferenceExpression) continue

        val parameter = analyze(wrapper) {
            val module = useSiteModule as? KaSourceModule
            if (module?.languageVersionSettings?.supportsFeature(LanguageFeature.ExplicitContextArguments) == false) return@analyze null
            val outer = resolvedFunction(wrapper)?.symbol ?: return@analyze null
            if (outer.callableId?.asSingleFqName()?.asString() != "kotlin.context") return@analyze null
            val suppliedParameter = lambda.functionLiteral.symbol.contextParameters.singleOrNull() ?: return@analyze null
            val inner = resolvedFunction(statement) ?: return@analyze null
            val function = inner.symbol as? KaNamedFunctionSymbol ?: return@analyze null
            val contexts = function.contextParameters
            if (contexts.size != inner.contextArguments.size) return@analyze null
            val target = contexts.zip(inner.contextArguments)
                .singleOrNull { (_, value) -> value.isProvidedBy(suppliedParameter) }?.first ?: return@analyze null
            val name = target.name
            if (name.isSpecial || name.asString() == "_" || function.valueParameters.any { it.name == name }) return@analyze null
            if (inner.dispatchReceiver?.isProvidedBy(suppliedParameter) == true ||
                inner.extensionReceiver?.isProvidedBy(suppliedParameter) == true
            ) return@analyze null
            val stableContext = suppliedReadStability(supplied) ?: return@analyze null
            if (qualified is KtSafeQualifiedExpression && !stableContext) return@analyze null
            if (qualified != null &&
                isIndependentRead(qualified.receiverExpression, suppliedParameter, requireStable = !stableContext) != true
            ) return@analyze null
            val valueArguments = call.valueArguments
            if (valueArguments.any { argument ->
                    argument.getArgumentExpression()?.let { isIndependentArgument(it, suppliedParameter, stableContext) } != true
                }
            ) return@analyze null
            if (statement.resolveToCallCandidates().any { candidate ->
                    val alternative = (candidate.candidate as? KaFunctionCall<*>)?.symbol as? KaNamedFunctionSymbol ?: return@any false
                    if (alternative == function) return@any false
                    val parameters = alternative.valueParameters
                    val acceptsAsValue = parameters.any { it.name == name }
                    if (!acceptsAsValue && alternative.contextParameters.none { it.name == name }) return@any false
                    val maxValueArguments = valueArguments.size + if (acceptsAsValue) 1 else 0
                    parameters.count { !it.hasDefaultValue && !it.isVararg } <= maxValueArguments
                }
            ) return@analyze null
            name.asString()
        } ?: continue

        inspection.registerProblem(callee, "Pass '$parameter' as a named context argument to the single call")
    }
}

listOf(
    InspectionKts(
        id = "pass-single-call-context-argument-directly",
        language = "kotlin",
        localTool = tool,
        name = "Pass the context argument directly to a single call",
        htmlDescription = """
            <html><body>
            Reports calls to <code>kotlin.context</code> whose supplied value binds one named context parameter of the only call in the block.
            Where explicit context arguments are enabled, passing the value by name keeps the context dependency visible at the call site.
            The inspection checks evaluation order, operand bindings and competing overload candidates before reporting.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WEAK_WARNING,
    ),
)
