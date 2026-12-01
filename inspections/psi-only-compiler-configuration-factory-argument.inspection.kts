import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.KaFunctionCall
import org.jetbrains.kotlin.analysis.api.resolution.successfulFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaConstructorSymbol
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedDeclaration
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPsiUtil
import org.jetbrains.kotlin.psi.KtThisExpression

val configurationFactoryId = "org.jetbrains.kotlin.cli.create"
val environmentId = "org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment"
val psiFactoryId = "org.jetbrains.kotlin.psi.KtPsiFactory"
val kindPropertyId = "org.jetbrains.kotlin.cli.parseTreeKind"
val psiKindId = "org.jetbrains.kotlin.syntax.PsiParseTreeKind"

fun KtExpression?.unwrapped(): KtExpression? = KtPsiUtil.deparenthesize(this)

fun KtExpression?.asCall(): KtCallExpression? = when (val expression = unwrapped()) {
    is KtCallExpression -> expression
    is KtDotQualifiedExpression -> expression.selectorExpression as? KtCallExpression
    else -> null
}

fun KtExpression?.asName(): KtNameReferenceExpression? = unwrapped() as? KtNameReferenceExpression

fun KtExpression?.projectAccess(): KtDotQualifiedExpression? =
    (unwrapped() as? KtDotQualifiedExpression)?.takeIf {
        it.selectorExpression.asName()?.getReferencedName() == "project"
    }

fun KtNameReferenceExpression.target(): KtNamedDeclaration? =
    references.mapNotNull { it.resolve() as? KtNamedDeclaration }.distinct().singleOrNull()

fun KaFunctionCall<*>.passedArgument(parameter: String): KtExpression? =
    valueArgumentMapping.entries.singleOrNull { it.value.name.asString() == parameter }?.key

fun KaSession.resolvedFunction(call: KtCallExpression): KaFunctionCall<*>? =
    call.resolveToCall()?.successfulFunctionCallOrNull()

fun KaSession.isDefaultConfiguration(call: KtCallExpression): Boolean {
    val resolved = resolvedFunction(call) ?: return false
    return resolved.symbol.callableId?.asSingleFqName()?.asString() == configurationFactoryId &&
        resolved.passedArgument("parseTreeKind") == null
}

fun KaSession.defaultEnvironmentConfiguration(
    environment: KtCallExpression,
    environmentNames: Set<String>,
    configurationNames: Set<String>,
): KtCallExpression? {
    if (environment.calleeExpression.asName()?.getReferencedName() !in environmentNames) return null
    val resolved = resolvedFunction(environment) ?: return null
    if (resolved.symbol.callableId?.asSingleFqName()?.asString() != "$environmentId.Companion.create") return null
    val factory = resolved.passedArgument("configuration").asCall() ?: return null
    return factory.takeIf {
        it.calleeExpression.asName()?.getReferencedName() in configurationNames && isDefaultConfiguration(it)
    }
}

fun KtFile.namesFor(id: String): Set<String> = buildSet {
    add(id.substringAfterLast('.'))
    for (directive in importDirectives) {
        if (directive.importedFqName?.asString() == id) directive.aliasName?.let { add(it) }
    }
}

val explicitPsiKindInspection = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val configurationNames = file.namesFor(configurationFactoryId)
    val environmentNames = file.namesFor("$environmentId.Companion.create") + "create"
    val applyNames = file.namesFor("kotlin.apply")
    val kindNames = file.namesFor(kindPropertyId)
    val psiKindNames = file.namesFor(psiKindId)
    val psiFactoryNames = file.namesFor(psiFactoryId)
    val reportedConfigurations = mutableSetOf<KtCallExpression>()
    val propertyConfigurations = mutableMapOf<KtProperty, KtCallExpression?>()

    for (call in file.descendantsOfType<KtCallExpression>()) {
        val calleeName = call.calleeExpression.asName()?.getReferencedName() ?: continue
        if (calleeName in applyNames) {
            val qualified = call.parent as? KtDotQualifiedExpression ?: continue
            val configuration = qualified.receiverExpression.asCall() ?: continue
            if (configuration.calleeExpression.asName()?.getReferencedName() !in configurationNames) continue
            val lambda = call.valueArguments.singleOrNull()?.getArgumentExpression().unwrapped() as? KtLambdaExpression
                ?: call.lambdaArguments.singleOrNull()?.getLambdaExpression()
                ?: continue
            val assignment = lambda.bodyExpression?.statements?.lastOrNull() as? KtBinaryExpression ?: continue
            if (assignment.operationToken != KtTokens.EQ) continue
            val left = assignment.left.unwrapped()
            val explicitReceiver = if (left is KtDotQualifiedExpression) {
                left.receiverExpression.unwrapped() as? KtThisExpression ?: continue
            } else null
            val assignedProperty = (if (left is KtDotQualifiedExpression) left.selectorExpression else left).asName() ?: continue
            if (assignedProperty.getReferencedName() !in kindNames) continue
            val value = when (val right = assignment.right.unwrapped()) {
                is KtDotQualifiedExpression -> right.selectorExpression.asName()
                else -> right.asName()
            } ?: continue
            if (value.getReferencedName() !in psiKindNames) continue

            val matches = analyze(call) {
                resolvedFunction(call)?.symbol?.callableId?.asSingleFqName()?.asString() == "kotlin.apply" &&
                    isDefaultConfiguration(configuration) &&
                    (explicitReceiver == null || explicitReceiver.instanceReference.references.mapNotNull { it.resolve() }
                        .distinct().singleOrNull().let { it == lambda.functionLiteral || it == lambda }) &&
                    assignedProperty.target()?.fqName?.asString() == kindPropertyId &&
                    value.target()?.fqName?.asString() == psiKindId
            }
            if (matches) inspection.registerProblem(assignedProperty, "Specify PsiParseTreeKind when creating this configuration, rather than assigning it in apply")
        } else if (calleeName in psiFactoryNames) {
            if (call.valueArguments.none { it.getArgumentExpression().projectAccess() != null }) continue
            val configuration = analyze(call) {
                val resolved = resolvedFunction(call) ?: return@analyze null
                val constructor = resolved.symbol as? KaConstructorSymbol ?: return@analyze null
                if (constructor.containingClassId?.asSingleFqName()?.asString() != psiFactoryId) return@analyze null
                val project = resolved.passedArgument("project").projectAccess() ?: return@analyze null
                val projectName = project.selectorExpression.asName() ?: return@analyze null
                if (projectName.target()?.fqName?.asString() != "$environmentId.project") return@analyze null

                val receiver = project.receiverExpression.unwrapped()
                receiver.asCall()?.let {
                    return@analyze defaultEnvironmentConfiguration(it, environmentNames, configurationNames)
                }
                val property = receiver.asName()?.target() as? KtProperty ?: return@analyze null
                if (property.containingFile != file || property.parent !is KtClassBody || property.isVar ||
                    !property.hasModifier(KtTokens.PRIVATE_KEYWORD) || property.getter != null
                ) return@analyze null
                if (property !in propertyConfigurations) {
                    propertyConfigurations[property] = property.initializer.asCall()?.let {
                        defaultEnvironmentConfiguration(it, environmentNames, configurationNames)
                    }
                }
                propertyConfigurations[property]
            }
            if (configuration != null && reportedConfigurations.add(configuration)) {
                inspection.registerProblem(configuration, "Specify PsiParseTreeKind for the compiler environment supplying this KtPsiFactory's project")
            }
        }
    }
}

listOf(
    InspectionKts(
        id = "psi-only-compiler-configuration-factory-argument",
        localTool = explicitPsiKindInspection,
        name = "PSI parse-tree kind not specified at configuration creation",
        htmlDescription = """
            <html><body>
            <p>Reports a compiler configuration created without an explicit parse-tree kind when the configuration's
            <code>apply</code> block ends by assigning <code>PsiParseTreeKind</code>, or when the configuration is passed
            directly to the compiler environment providing the project for a <code>KtPsiFactory</code>.</p>
            <p>Choose <code>PsiParseTreeKind</code> at creation for configurations intended to process PSI.
            This makes the intended mode explicit instead of relying on the factory's default.</p>
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
