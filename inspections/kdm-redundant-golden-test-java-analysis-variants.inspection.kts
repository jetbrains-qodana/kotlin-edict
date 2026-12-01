import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.KaFunctionCall
import org.jetbrains.kotlin.analysis.api.resolution.KaSuccessCallInfo
import org.jetbrains.kotlin.analysis.api.resolution.KaVariableAccessCall
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtPrefixExpression
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPsiUtil
import org.jetbrains.kotlin.psi.KtQualifiedExpression

val legacyFlag = "org.jetbrains.dokka.analysis.enableExperimentalSymbolsJavaAnalysis"
val legacyVariant = "java-symbols"
val flagReader = "java.lang.Boolean.getBoolean"
val singletonList = "kotlin.collections.listOf"
val emptyListFactory = "kotlin.collections.emptyList"
val goldenAssertions = setOf(
    "org.jetbrains.kotlin.analysis.test.framework.base.AbstractAnalysisApiBasedTest.assertEqualsToTestOutputFile",
    "org.jetbrains.kotlin.analysis.test.data.manager.ManagedTestAssertions.assertEqualsToTestDataFile",
)

fun KtExpression?.singleExpression(): KtExpression? {
    val expression = KtPsiUtil.deparenthesize(this)
    return if (expression is KtBlockExpression) {
        KtPsiUtil.deparenthesize(expression.statements.singleOrNull())
    } else {
        expression
    }
}

fun KtExpression?.callExpression(): KtCallExpression? = when (val expression = singleExpression()) {
    is KtCallExpression -> expression
    is KtQualifiedExpression -> expression.selectorExpression as? KtCallExpression
    else -> null
}

fun KtCallExpression.calleeName(): String? =
    (calleeExpression as? KtNameReferenceExpression)?.getReferencedName()

fun KaSession.resolvedFunction(call: KtCallExpression): KaFunctionCall<*>? =
    (call.resolveToCall() as? KaSuccessCallInfo)?.call as? KaFunctionCall<*>

fun KaFunctionCall<*>.qualifiedName(): String? =
    symbol.callableId?.asSingleFqName()?.asString()

fun KaSession.isFlagRead(call: KtCallExpression, aliases: Map<String, String>): Boolean {
    val name = call.calleeName() ?: return false
    if (name != "getBoolean" && aliases[name] != flagReader) return false
    val key = call.valueArguments.singleOrNull()?.getArgumentExpression() ?: return false
    return key.evaluate()?.value == legacyFlag && resolvedFunction(call)?.qualifiedName() == flagReader
}

fun KaSession.legacyListKind(expression: KtExpression?, aliases: Map<String, String>): Int? {
    val call = expression.callExpression() ?: return null
    val name = call.calleeName() ?: return null
    val expected = when (name) {
        "listOf" -> singletonList
        "emptyList" -> emptyListFactory
        else -> aliases[name]?.takeIf { it == singletonList || it == emptyListFactory } ?: return null
    }
    val arguments = call.valueArguments
    if (call.lambdaArguments.isNotEmpty()) return null
    val kind = when (arguments.size) {
        0 -> 0
        1 -> {
            if (expected != singletonList) return null
            val argument = arguments.single()
            if (argument.getSpreadElement() != null || argument.getArgumentExpression()?.evaluate()?.value != legacyVariant) return null
            1
        }
        else -> return null
    }
    return kind.takeIf { resolvedFunction(call)?.qualifiedName() == expected }
}

fun KaSession.legacySelector(expression: KtIfExpression, aliases: Map<String, String>): KtCallExpression? {
    val condition = expression.condition.singleExpression()
    val read = if (condition is KtPrefixExpression && condition.operationToken == KtTokens.EXCL) {
        condition.baseExpression.callExpression()
    } else {
        condition.callExpression()
    } ?: return null
    if (!isFlagRead(read, aliases)) return null
    val whenTrue = legacyListKind(expression.then, aliases) ?: return null
    val whenFalse = legacyListKind(expression.`else`, aliases) ?: return null
    return read.takeIf { whenTrue != whenFalse }
}

val obsoleteGoldenVariant = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val aliases = file.importDirectives.mapNotNull { directive ->
        val alias = directive.aliasName ?: return@mapNotNull null
        val imported = directive.importedFqName?.asString() ?: return@mapNotNull null
        alias to imported
    }.toMap()
    val properties = file.descendantsOfType<KtProperty>().mapNotNull { property ->
        val body = property.getter?.bodyExpression ?: property.initializer
        val conditional = body.singleExpression() as? KtIfExpression ?: return@mapNotNull null
        property to conditional
    }.toList()
    val assertions = file.descendantsOfType<KtCallExpression>().filter { call ->
        val name = call.calleeName()
        name == "assertEqualsToTestOutputFile" || name == "assertEqualsToTestDataFile" || aliases[name] in goldenAssertions
    }.toList()
    if (properties.isEmpty() && assertions.isEmpty()) return@localInspection

    analyze(file) {
        val matchingGetters = mutableSetOf<KtProperty>()
        for ((property, conditional) in properties) {
            val read = legacySelector(conditional, aliases) ?: continue
            if (property.isTopLevel && !property.isVar && property.getter != null) matchingGetters += property
            inspection.registerProblem(read.calleeExpression ?: read, "Remove this legacy Dokka Java analyzer golden variant")
        }
        for (call in assertions) {
            val resolved = resolvedFunction(call) ?: continue
            if (resolved.qualifiedName() !in goldenAssertions) continue
            val argument = resolved.valueArgumentMapping.entries.singleOrNull { it.value.name.asString() == "variantChain" }?.key ?: continue
            val expression = argument.singleExpression()
            val selectsLegacyVariant = when (expression) {
                is KtIfExpression -> legacySelector(expression, aliases) != null
                is KtNameReferenceExpression, is KtQualifiedExpression -> {
                    val access = (expression.resolveToCall() as? KaSuccessCallInfo)?.call as? KaVariableAccessCall
                    val target = access?.symbol?.psi as? KtProperty
                    target != null && target in matchingGetters
                }
                else -> false
            }
            if (selectsLegacyVariant) inspection.registerProblem(argument, "Do not pass the legacy Dokka Java analyzer golden variant")
        }
    }
}

listOf(
    InspectionKts(
        id = "kdm-redundant-golden-test-java-analysis-variants",
        language = "kotlin",
        localTool = obsoleteGoldenVariant,
        name = "Obsolete Dokka Java analyzer golden variant",
        htmlDescription = """
            <html><body>
            Reports property getters and variable initializers that use the retired Dokka Java analyzer mode flag
            to choose between the <code>java-symbols</code> variant and the default output. Also reports variant-chain
            arguments to supported golden assertions when they make that choice inline or directly reference a
            matching top-level getter in the same file.
            Use the default golden output where the two analyzer modes are no longer tested separately.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
