import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiField
import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.resolution.KaExplicitReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.KaFunctionCall
import org.jetbrains.kotlin.analysis.api.resolution.KaImplicitReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.KaSuccessCallInfo
import org.jetbrains.kotlin.analysis.api.resolution.KaVariableAccessCall
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaCallableSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaReceiverParameterSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSyntheticJavaPropertySymbol
import org.jetbrains.kotlin.analysis.api.types.isSubtypeOf
import org.jetbrains.kotlin.name.CallableId
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.psi.*

val configurationClass = ClassId.topLevel(FqName("org.gradle.api.artifacts.Configuration"))
val attributeContainerClass = ClassId.topLevel(FqName("org.gradle.api.attributes.AttributeContainer"))
val configurableAttributesClass = ClassId.topLevel(FqName("org.gradle.api.attributes.HasConfigurableAttributes"))
val hasAttributesClass = ClassId.topLevel(FqName("org.gradle.api.attributes.HasAttributes"))
val artifactTypeDefinition = "org.gradle.api.artifacts.type.ArtifactTypeDefinition"
val artifactTypeKey = "ARTIFACT_TYPE_ATTRIBUTE"

@Language("HTML")
val htmlDescription = """
    <html><body>
    Reports assignments of <code>ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE</code> directly to a Gradle configuration.
    To request an artifact type, set the attribute on an artifact view instead. For outgoing artifacts, declare the artifact type on the artifact.
    </body></html>
""".trimIndent()

fun KtCallExpression.calleeName(): String? =
    (calleeExpression as? KtNameReferenceExpression)?.getReferencedName()

fun KtExpression.qualifiedSelector(): KtExpression =
    (this as? KtQualifiedExpression)?.selectorExpression ?: this

fun KtCallExpression.explicitReceiver(): KtExpression? =
    (parent as? KtQualifiedExpression)?.takeIf { it.selectorExpression == this }?.receiverExpression

fun KaSession.isApiMember(symbol: KaCallableSymbol, owners: Set<ClassId>, name: String): Boolean {
    fun matches(declaration: KaCallableSymbol): Boolean {
        val id = declaration.callableId ?: return false
        return id.classId in owners && id.callableName.asString() == name
    }
    return matches(symbol) || symbol.allOverriddenSymbols.any(::matches)
}

val attributesOwners = setOf(configurationClass, configurableAttributesClass, hasAttributesClass)
val setterOwners = setOf(attributeContainerClass)
val setterNames = setOf("attribute", "attributeProvider")
val fluentNames = setterNames + "addAllLater"
val withCallable = CallableId(FqName("kotlin"), Name.identifier("with"))

fun KaSession.resolveFunctionCall(call: KtCallExpression): KaFunctionCall<*>? =
    (call.resolveToCall() as? KaSuccessCallInfo)?.call as? KaFunctionCall<*>

fun KtExpression.isAttributesGetterSelector(): Boolean = when (this) {
    is KtNameReferenceExpression -> getReferencedName() == "attributes"
    is KtCallExpression -> calleeName() == "getAttributes"
    else -> false
}

fun KtExpression.isPossibleAttributesReceiver(): Boolean {
    val selector = qualifiedSelector()
    return selector.isAttributesGetterSelector() ||
        (this is KtQualifiedExpression && selector is KtCallExpression && selector.calleeName() in fluentNames)
}

fun KaSession.isConfigurationAttributes(selector: KtExpression): Boolean {
    val access = (selector.resolveToCall() as? KaSuccessCallInfo)?.call ?: return false
    when (access) {
        is KaVariableAccessCall -> {
            val getter = (access.symbol as? KaSyntheticJavaPropertySymbol)?.javaGetterSymbol ?: return false
            return access.dispatchReceiver?.type?.isSubtypeOf(configurationClass) == true &&
                isApiMember(getter, attributesOwners, "getAttributes")
        }
        is KaFunctionCall<*> -> return access.dispatchReceiver?.type?.isSubtypeOf(configurationClass) == true &&
            isApiMember(access.symbol, attributesOwners, "getAttributes")
        else -> return false
    }
}

fun KaSession.isFromConfiguration(
    expression: KtExpression?,
    origins: MutableMap<KtExpression, Boolean>,
): Boolean {
    if (expression == null) return false
    origins[expression]?.let { return it }
    var current = KtPsiUtil.deparenthesize(expression) ?: return false.also { origins[expression] = it }
    val pending = mutableListOf<Pair<KtQualifiedExpression, KtCallExpression>>()
    var fromConfiguration: Boolean
    while (true) {
        ProgressManager.checkCanceled()
        val cached = origins[current]
        if (cached != null) {
            fromConfiguration = cached
            break
        }
        val selector = current.qualifiedSelector()
        val receiver = if (current is KtQualifiedExpression && selector is KtCallExpression && selector.calleeName() in fluentNames) {
            KtPsiUtil.deparenthesize(current.receiverExpression)
        } else null
        if (receiver == null) {
            fromConfiguration = selector.isAttributesGetterSelector() && isConfigurationAttributes(selector)
            origins[current] = fromConfiguration
            break
        }
        pending.add((current as KtQualifiedExpression) to (selector as KtCallExpression))
        current = receiver
    }
    for ((qualified, call) in pending.asReversed()) {
        ProgressManager.checkCanceled()
        fromConfiguration = fromConfiguration && resolveFunctionCall(call)?.let { resolved ->
            call.calleeName()?.let { name -> isApiMember(resolved.symbol, setterOwners, name) } == true
        } == true
        origins[qualified] = fromConfiguration
    }
    origins[expression] = fromConfiguration
    return fromConfiguration
}

fun KtCallExpression.containingDirectLambda(): KtLambdaExpression? {
    val statement = (parent as? KtQualifiedExpression)?.takeIf { it.selectorExpression == this } ?: this
    val block = statement.parent as? KtBlockExpression ?: return null
    return (block.parent as? KtFunctionLiteral)?.parent as? KtLambdaExpression
}

fun KtLambdaExpression.receivingCall(): KtCallExpression? {
    val argument = parent as? KtValueArgument ?: return null
    val argumentList = argument.parent as? KtValueArgumentList
    val call = (argumentList?.parent ?: argument.parent) as? KtCallExpression ?: return null
    return call.takeIf { it.calleeName() == "attributes" || it.calleeName() == "with" }
}

fun KaSession.isConfigurationAttributesLambda(
    setter: KaFunctionCall<*>,
    lambda: KtLambdaExpression,
    receivingCall: KtCallExpression,
    origins: MutableMap<KtExpression, Boolean>,
): Boolean {
    val lambdaSymbol = lambda.functionLiteral.symbol
    val sameReceiver = when (val receiver = setter.dispatchReceiver) {
        is KaExplicitReceiverValue -> {
            val reference = KtPsiUtil.deparenthesize(receiver.expression) as? KtNameReferenceExpression ?: return false
            val access = (reference.resolveToCall() as? KaSuccessCallInfo)?.call as? KaVariableAccessCall ?: return false
            lambdaSymbol.valueParameters.singleOrNull() == access.symbol
        }
        is KaImplicitReceiverValue -> (receiver.symbol as? KaReceiverParameterSymbol)?.owningCallableSymbol == lambdaSymbol
        else -> false
    }
    if (!sameReceiver) return false
    val action = resolveFunctionCall(receivingCall) ?: return false
    if (receivingCall.calleeName() == "with") {
        if (setter.dispatchReceiver !is KaImplicitReceiverValue || action.symbol.callableId != withCallable) return false
        val arguments = receivingCall.valueArguments
        val receiver = arguments.firstOrNull { it.getArgumentName()?.asName?.asString() == "receiver" }
            ?: arguments.firstOrNull()?.takeUnless { it.isNamed() }
        return isFromConfiguration(receiver?.getArgumentExpression(), origins)
    }
    return action.dispatchReceiver?.type?.isSubtypeOf(configurationClass) == true &&
        isApiMember(action.symbol, attributesOwners, "attributes")
}

val artifactTypeAttributeSetOnConfiguration = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val keyNames = file.importDirectives.mapNotNull { directive ->
        directive.aliasName?.takeIf { directive.importedFqName?.asString() == "$artifactTypeDefinition.$artifactTypeKey" }
    }.toSet() + artifactTypeKey

    val origins = mutableMapOf<KtExpression, Boolean>()
    file.descendantsOfType<KtCallExpression>().forEach { call ->
        val setterName = call.calleeName() ?: return@forEach
        if (setterName !in setterNames) return@forEach
        val keyExpression = KtPsiUtil.deparenthesize(call.valueArguments.firstOrNull()?.getArgumentExpression()) ?: return@forEach
        val reference = keyExpression.qualifiedSelector() as? KtNameReferenceExpression ?: return@forEach
        if (reference.getReferencedName() !in keyNames) return@forEach

        val receiver = KtPsiUtil.deparenthesize(call.explicitReceiver())?.takeIf { it.isPossibleAttributesReceiver() }
        val lambda = call.containingDirectLambda()
        val receivingCall = lambda?.receivingCall()
        if (receiver == null && receivingCall == null) return@forEach

        val key = reference.reference?.resolve() as? PsiField ?: return@forEach
        if (key.name != artifactTypeKey || key.containingClass?.qualifiedName != artifactTypeDefinition) return@forEach

        val setsConfigurationAttribute = analyze(call) {
            val setter = resolveFunctionCall(call) ?: return@analyze false
            if (!isApiMember(setter.symbol, setterOwners, setterName)) return@analyze false
            isFromConfiguration(receiver, origins) ||
                (lambda != null && receivingCall != null && isConfigurationAttributesLambda(setter, lambda, receivingCall, origins))
        }
        if (setsConfigurationAttribute) {
            inspection.registerProblem(call, "Artifact type is set directly on a Gradle configuration")
        }
    }
}

listOf(
    InspectionKts(
        id = "artifact-type-attribute-set-on-configuration",
        language = "kotlin",
        localTool = artifactTypeAttributeSetOnConfiguration,
        name = "Artifact type attribute set directly on a Gradle configuration",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
    ),
)
