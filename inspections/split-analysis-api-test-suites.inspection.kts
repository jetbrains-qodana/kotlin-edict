import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiElement
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.successfulFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaFunctionSymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.isSubtypeOf
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.psi.*

val analysisTestBase = "org.jetbrains.kotlin.analysis.test.framework.base.AbstractAnalysisApiBasedTest"
val analysisTestBaseId = ClassId.topLevel(FqName(analysisTestBase))
val diagnosticsFunction = "org.jetbrains.kotlin.analysis.api.diagnostics.diagnostics"
val generatorPackage = "org.jetbrains.kotlin.generators.dsl"
val testHook = "doTestByMainModuleAndOptionalMainFile"

fun KtCallExpression.calleeName(): String? = (calleeExpression as? KtNameReferenceExpression)?.getReferencedName()

fun KtCallExpression.trailingBody(): KtBlockExpression? = lambdaArguments.singleOrNull()?.getLambdaExpression()?.bodyExpression

fun KtExpression?.plainString(): String? {
    val entries = (this as? KtStringTemplateExpression)?.entries ?: return null
    if (entries.isEmpty()) return ""
    return (entries.singleOrNull() as? KtLiteralStringTemplateEntry)?.text
}

fun KaSession.function(call: KtCallExpression): KaFunctionSymbol? =
    call.resolveToCall()?.successfulFunctionCallOrNull()?.symbol

fun KaFunctionSymbol.fqName(): String? = callableId?.asSingleFqName()?.asString()

fun KaClassType.fqName(): String = classId.asSingleFqName().asString()

data class Registration(val call: KtCallExpression, val runner: String, val path: String, val explicitlyNamed: Boolean)

fun KaSession.registration(call: KtCallExpression): Registration? {
    if (call.calleeName() != "testClass") return null
    val runnerTypeRef = call.typeArguments.singleOrNull()?.typeReference ?: return null
    val model = call.trailingBody()?.statements?.singleOrNull() as? KtCallExpression ?: return null
    if (model.calleeName() != "model" || model.lambdaArguments.isNotEmpty()) return null
    val rootArg = model.valueArguments.singleOrNull() ?: return null
    if (rootArg.isNamed() && rootArg.getArgumentName()?.asName?.asString() != "relativeRootPath") return null
    val root = rootArg.getArgumentExpression().plainString()?.takeIf { it.isNotBlank() } ?: return null
    val nameArgs = call.valueArgumentList?.arguments.orEmpty()
    val explicitlyNamed = nameArgs.isNotEmpty()
    if (explicitlyNamed) {
        val nameArg = nameArgs.singleOrNull() ?: return null
        if (nameArg.isNamed() && nameArg.getArgumentName()?.asName?.asString() != "suiteTestClassName") return null
        if (nameArg.getArgumentExpression().plainString().isNullOrBlank()) return null
    }
    if (function(call)?.fqName() != "$generatorPackage.TestGroup.testClass") return null
    if (function(model)?.fqName() != "$generatorPackage.TestGroup.TestClass.model") return null
    val runnerType = runnerTypeRef.type as? KaClassType ?: return null
    if (!runnerType.isSubtypeOf(analysisTestBaseId)) return null
    return Registration(call, runnerType.fqName(), root, explicitlyNamed)
}

fun KaSession.splitRegistrations(group: KtCallExpression): List<KtCallExpression> {
    val statements = group.trailingBody()?.statements ?: return emptyList()
    val registrations = statements.filterIsInstance<KtCallExpression>().filter { it.calleeName() == "testClass" }
    if (registrations.size < 2 || function(group)?.fqName() != "$generatorPackage.TestGroupSuite.testGroup") return emptyList()
    val defaults = mutableMapOf<String, MutableSet<String>>()
    val named = mutableListOf<Registration>()
    for (call in registrations) {
        ProgressManager.checkCanceled()
        val registration = registration(call) ?: continue
        if (registration.explicitlyNamed) named.add(registration)
        else defaults.getOrPut(registration.runner) { mutableSetOf() }.add(registration.path)
    }
    return named.mapNotNull { registration ->
        val paths = defaults[registration.runner] ?: return@mapNotNull null
        registration.call.takeIf { paths.size > 1 || registration.path !in paths }
    }
}

data class HookKey(val renderer: KaFunctionSymbol, val outputExtension: String)

data class GoldenHook(val key: HookKey, val analysis: KtCallExpression, val addsDiagnostics: Boolean)

fun KtForExpression.nestedLoops(): List<KtForExpression> = when (val body = body) {
    is KtForExpression -> listOf(body)
    is KtBlockExpression -> body.statements.filterIsInstance<KtForExpression>()
    else -> emptyList()
}

fun diagnosticCall(loop: KtForExpression): KtCallExpression? {
    val range = loop.loopRange
    val expression = (range as? KtAnnotatedExpression)?.baseExpression ?: range
    val call = (expression as? KtDotQualifiedExpression)?.selectorExpression as? KtCallExpression ?: return null
    return call.takeIf { it.calleeName() == "diagnostics" }
}

fun KaSession.hasDirectDiagnosticInitializer(property: KtProperty): Boolean {
    if (property.isVar) return false
    var expression = property.initializer
    val selectors = mutableListOf<KtCallExpression>()
    while (expression != null) {
        ProgressManager.checkCanceled()
        expression = when (val current = expression) {
            is KtAnnotatedExpression -> current.baseExpression
            is KtParenthesizedExpression -> current.expression
            is KtQualifiedExpression -> {
                val call = current.selectorExpression as? KtCallExpression ?: return false
                if (call.calleeName() == "diagnostics" && function(call)?.fqName() == diagnosticsFunction) {
                    return selectors.all { function(it) != null }
                }
                selectors.add(call)
                current.receiverExpression
            }
            else -> return false
        }
    }
    return false
}

fun KaSession.goldenHook(declaration: KtNamedFunction): GoldenHook? {
    val owner = declaration.parent?.parent as? KtClass ?: return null
    val directBase = owner.superTypeListEntries.singleOrNull()?.typeReference ?: return null
    val moduleParameter = declaration.valueParameters.getOrNull(1) ?: return null
    val body = declaration.bodyBlockExpression?.statements ?: return null
    val assertion = body.lastOrNull() as? KtCallExpression ?: return null
    if (assertion.calleeName() != "assertEqualsToTestOutputFile" || assertion.valueArguments.size !in 1..2) return null
    val result = body.getOrNull(body.lastIndex - 1) as? KtProperty ?: return null
    val analysis = result.initializer as? KtCallExpression ?: return null
    if (analysis.calleeName() != "analyzeForTest") return null
    val analysisBody = analysis.trailingBody()?.statements ?: return null
    val renderer = analysisBody.lastOrNull() as? KtCallExpression ?: return null
    val arguments = renderer.valueArguments
    if (renderer.lambdaArguments.isNotEmpty() || arguments.size !in 1..2 || arguments.any { it.isNamed() || it.getSpreadElement() != null }) return null
    val files = arguments.first().getArgumentExpression() as? KtDotQualifiedExpression ?: return null
    val module = files.receiverExpression as? KtNameReferenceExpression ?: return null
    val filesProperty = files.selectorExpression as? KtNameReferenceExpression ?: return null
    if (filesProperty.getReferencedName() != "psiFiles") return null
    val actualArg = assertion.valueArguments.first()
    if (actualArg.isNamed() && actualArg.getArgumentName()?.asName?.asString() != "actual") return null
    val resultReference = actualArg.getArgumentExpression() as? KtNameReferenceExpression ?: return null
    val suffixArg = assertion.valueArguments.getOrNull(1)
    if (suffixArg?.isNamed() == true && suffixArg.getArgumentName()?.asName?.asString() != "extension") return null
    val suffix = if (suffixArg == null) null else suffixArg.getArgumentExpression().plainString() ?: return null
    val extra = if (arguments.size == 2) arguments[1].getArgumentExpression() as? KtNameReferenceExpression ?: return null else null
    val diagnosticCalls = if (extra != null) {
        analysisBody.asSequence().filterIsInstance<KtForExpression>()
            .flatMap { loop -> sequenceOf(loop) + loop.nestedLoops().asSequence() }
            .mapNotNull { diagnosticCall(it) }.toList()
    } else {
        if (analysisBody.size != 1) return null
        emptyList()
    }

    if ((directBase.type as? KaClassType)?.fqName() != analysisTestBase) return null
    if (module.mainReference.resolve() != moduleParameter || filesProperty.mainReference.resolve() == null) return null
    if (resultReference.mainReference.resolve() != result) return null
    val assertionFunction = function(assertion) ?: return null
    if (assertionFunction.fqName() != "$analysisTestBase.assertEqualsToTestOutputFile") return null
    val outputExtension = suffix ?: (assertionFunction.valueParameters.getOrNull(1)?.psi as? KtParameter)
        ?.defaultValue.plainString() ?: return null
    if (function(analysis)?.fqName() != "$analysisTestBase.analyzeForTest") return null
    val rendererFunction = function(renderer) ?: return null
    val rendererId = rendererFunction.callableId ?: return null
    if (rendererId.classId != null) return null
    if (rendererFunction.valueParameters.getOrNull(1)?.hasDefaultValue != true) return null
    if (extra != null) {
        val extraDeclaration = extra.mainReference.resolve() as? KtProperty ?: return null
        if (extraDeclaration.parent != renderer.parent) return null
        if (diagnosticCalls.none { function(it)?.fqName() == diagnosticsFunction } &&
            !hasDirectDiagnosticInitializer(extraDeclaration)
        ) return null
    }
    return GoldenHook(HookKey(rendererFunction, outputExtension), analysis, addsDiagnostics = extra != null)
}

val splitTestSuites = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val groups = file.descendantsOfType<KtCallExpression>().filter { it.calleeName() == "testGroup" }.toList()
    val hooks = file.declarations.filterIsInstance<KtClass>().filter { it.hasModifier(KtTokens.ABSTRACT_KEYWORD) }
        .flatMap { owner -> owner.declarations.filterIsInstance<KtNamedFunction>() }
        .filter { it.name == testHook && it.hasModifier(KtTokens.OVERRIDE_KEYWORD) }
    if (groups.isEmpty() && hooks.size < 2) return@localInspection
    analyze(file) {
        for (group in groups) {
            ProgressManager.checkCanceled()
            for (registration in splitRegistrations(group)) {
                inspection.registerProblem(registration.calleeExpression ?: registration,
                    "Same Analysis API test runner and default model options are registered in separate suites; consider grouping the models in one suite")
            }
        }
        if (hooks.size >= 2) {
            val summaries = hooks.mapNotNull { hook ->
                ProgressManager.checkCanceled()
                goldenHook(hook)
            }
            val plainKeys = summaries.filterNot { it.addsDiagnostics }.mapTo(mutableSetOf()) { it.key }
            for (hook in summaries) {
                if (hook.addsDiagnostics && hook.key in plainKeys) {
                    inspection.registerProblem(hook.analysis.calleeExpression ?: hook.analysis,
                        "Another golden-test hook uses the same renderer and output extension with the extra renderer argument omitted; consider sharing the rendering and assertion logic")
                }
            }
        }
    }
}

listOf(
    InspectionKts(
        id = "split-analysis-api-test-suites",
        language = "kotlin",
        localTool = splitTestSuites,
        name = "Split suites for shared Analysis API test behavior",
        htmlDescription = """
            <html><body>
            Reports a separately named test suite when it and the default suite in the same group use the same Analysis API test
            runner and default model settings for different fixture directories. It also reports a golden-test hook with a
            diagnostics query and an extra renderer argument when a sibling hook uses the same rendering function with that
            argument omitted and checks the same output extension. Review whether the fixtures can share a suite or the
            runners can share their golden-test logic.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
