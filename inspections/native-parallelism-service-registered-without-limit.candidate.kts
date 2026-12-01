import com.intellij.openapi.progress.ProgressManager
import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.components.*
import org.jetbrains.kotlin.analysis.api.resolution.KaFunctionCall
import org.jetbrains.kotlin.analysis.api.resolution.KaSuccessCallInfo
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaCallableSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSamConstructorSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSyntheticJavaPropertySymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaFlexibleType
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.analysis.api.types.isMarkedNullable
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.psi.*

val attachmentName = "usesService"
val registrationName = "registerKotlinNativeParallelismLimitService"
val propertyStrategyName = "maxParallelUsagesFromGradleProperty"
val taskType = "org.gradle.api.Task"
val intType = "kotlin.Int"
val gradleReceivers = setOf("org.gradle.api.Project", "org.gradle.api.invocation.Gradle")
val serviceType = ClassId.topLevel(FqName("org.gradle.api.services.BuildService"))
val providerType = "org.gradle.api.provider.Provider"
val providerFactoryType = "org.gradle.api.provider.ProviderFactory"

fun KtCallExpression.calleeName(): String? =
    (calleeExpression as? KtNameReferenceExpression)?.getReferencedName()

fun KtExpression.directCall(): KtCallExpression? = when (val expression = KtPsiUtil.deparenthesize(this)) {
    is KtCallExpression -> expression
    is KtDotQualifiedExpression -> expression.selectorExpression as? KtCallExpression
    else -> null
}

fun KaType.className(): String? = (this as? KaClassType)?.classId?.asSingleFqName()?.asString()

fun KaSession.resolvedCall(call: KtCallExpression): KaFunctionCall<*>? =
    (call.resolveToCall() as? KaSuccessCallInfo)?.call as? KaFunctionCall<*>

fun KaSession.isMember(symbol: KaCallableSymbol, owner: String, name: String): Boolean {
    fun matches(declaration: KaCallableSymbol): Boolean {
        val id = declaration.callableId ?: return false
        return id.callableName.asString() == name && id.classId?.asSingleFqName()?.asString() == owner
    }
    return matches(symbol) || symbol.allOverriddenSymbols.any(::matches)
}

fun KaSession.isInlinePropertyStrategy(argument: KtExpression, strategyType: KaClassType): Boolean {
    val lambda = when (val expression = KtPsiUtil.deparenthesize(argument)) {
        is KtLambdaExpression -> expression
        is KtCallExpression -> {
            if (expression.calleeName() != strategyType.classId.shortClassName.asString()) return false
            val body = expression.valueArguments.singleOrNull()?.getArgumentExpression() as? KtLambdaExpression ?: return false
            val constructor = resolvedCall(expression)?.symbol as? KaSamConstructorSymbol ?: return false
            if (constructor.returnType.className() != strategyType.className()) return false
            body
        }
        else -> return false
    }
    val result = lambda.bodyExpression?.statements?.singleOrNull()?.let { KtPsiUtil.deparenthesize(it) }
        as? KtSafeQualifiedExpression ?: return false
    val parse = result.selectorExpression as? KtCallExpression ?: return false
    if (parse.calleeName() != "toIntOrNull" || parse.valueArguments.isNotEmpty()) return false
    val read = KtPsiUtil.deparenthesize(result.receiverExpression) as? KtDotQualifiedExpression ?: return false
    val propertyLookup = read.receiverExpression.directCall() ?: return false
    if (propertyLookup.calleeName() != "gradleProperty") return false

    val getter = when (val selector = read.selectorExpression) {
        is KtNameReferenceExpression -> {
            if (selector.getReferencedName() != "orNull") return false
            (selector.mainReference.resolveToSymbol() as? KaSyntheticJavaPropertySymbol)?.javaGetterSymbol
        }
        is KtCallExpression -> {
            if (selector.calleeName() != "getOrNull" || selector.valueArguments.isNotEmpty()) return false
            resolvedCall(selector)?.symbol
        }
        else -> null
    } ?: return false
    if (!isMember(getter, providerType, "getOrNull")) return false
    val property = resolvedCall(propertyLookup)?.symbol ?: return false
    if (!isMember(property, providerFactoryType, "gradleProperty")) return false
    val parser = resolvedCall(parse)?.symbol ?: return false
    val parserId = parser.callableId ?: return false
    return parserId.classId == null && parserId.asSingleFqName().asString() == "kotlin.text.toIntOrNull" &&
        parser.receiverParameter?.returnType?.className() == "kotlin.String"
}

fun KaSession.mayOmitLimit(registration: KtCallExpression): Boolean {
    val registrationCall = resolvedCall(registration) ?: return false
    val symbol = registrationCall.symbol
    val id = symbol.callableId ?: return false
    if (id.classId != null || id.callableName.asString() != registrationName) return false
    if (symbol.receiverParameter?.returnType?.className() !in gradleReceivers) return false
    val declaredReturnType = symbol.returnType
    val returnType = ((declaredReturnType as? KaFlexibleType)?.lowerBound ?: declaredReturnType) as? KaClassType ?: return false
    if (returnType.className() != providerType || returnType.typeArguments.singleOrNull()?.type?.isSubtypeOf(serviceType) != true) return false

    for ((argument, parameter) in registrationCall.valueArgumentMapping) {
        when (parameter.symbol.name.asString()) {
            "maxParallelUsages" -> {
                val declaredType = parameter.symbol.returnType
                val argumentType = argument.expressionType ?: return false
                return declaredType.className() == intType && declaredType.isMarkedNullable && argumentType.isMarkedNullable
            }
            "maxParallelUsagesCalculatorStrategy" -> {
                val strategyType = parameter.symbol.returnType as? KaClassType ?: return false
                val strategyId = strategyType.classId
                if (strategyId.packageFqName != id.packageName || strategyId.shortClassName.asString() != "MaxParallelUsagesCalculatorStrategy") return false
                if (registrationCall.valueArgumentMapping.values.any { it.symbol.isVararg }) return false
                if (isInlinePropertyStrategy(argument, strategyType)) return true
                val factoryCall = argument.directCall() ?: return false
                if (factoryCall.calleeName() != propertyStrategyName) return false
                val factory = resolvedCall(factoryCall)?.symbol ?: return false
                val factoryId = factory.callableId ?: return false
                return factoryId.classId == null && factoryId.packageName == id.packageName &&
                    factoryId.callableName.asString() == propertyStrategyName &&
                    factory.returnType.className() == strategyType.className()
            }
        }
    }
    return false
}

val optionalParallelismServiceInspection = localInspection { psiFile, inspection ->
    if (psiFile !is KtFile) return@localInspection
    for (attachment in psiFile.descendantsOfType<KtCallExpression>()) {
        ProgressManager.checkCanceled()
        if (attachment.calleeName() != attachmentName) continue
        val registration = attachment.valueArguments.singleOrNull()?.getArgumentExpression()?.directCall() ?: continue
        if (registration.calleeName() != registrationName) continue
        val shouldReport = analyze(attachment) {
            val taskCall = resolvedCall(attachment) ?: return@analyze false
            isMember(taskCall.symbol, taskType, attachmentName) && mayOmitLimit(registration)
        }
        if (shouldReport) {
            inspection.registerProblem(attachment.calleeExpression ?: continue, "Native parallelism service is attached even when its configured limit can be absent")
        }
    }
}

@Language("HTML")
val htmlDescription = """
    <html><body>
    Reports a Gradle task that directly attaches a Kotlin/Native parallelism service registered with a nullable maximum
    or a Gradle-property-only limit strategy without a fallback. With no maximum the limiting service adds no cap.
    Register and attach the service only when a maximum is available, or supply a fallback limit.
    </body></html>
""".trimIndent()

listOf(
    InspectionKts(
        id = "native-parallelism-service-registered-without-limit",
        localTool = optionalParallelismServiceInspection,
        name = "Kotlin/Native parallelism service attached with an optional limit",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
