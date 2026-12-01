import com.intellij.openapi.progress.ProgressManager
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotation
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotationValue
import org.jetbrains.kotlin.analysis.api.components.*
import org.jetbrains.kotlin.analysis.api.resolution.KaFunctionCall
import org.jetbrains.kotlin.analysis.api.resolution.successfulFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.symbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.psi.*

val kgp = "org.jetbrains.kotlin.gradle"
val testbase = "$kgp.testbase"
val federation = "org.jetbrains.kotlin.testFederation"
val junitTag = "org.junit.jupiter.api.Tag"
val buildToolsTag = "contract:BuildToolsApi"
val gradleTag = "contract:Gradle"
val gradleTests = setOf("GradleTest", "GradleAndroidTest", "GradleWithJdkTest", "GradleWithCompilerVersionTest")
val junitTests = setOf(
    "org.junit.jupiter.api.Test",
    "org.junit.jupiter.params.ParameterizedTest",
    "org.junit.jupiter.api.RepeatedTest",
    "org.junit.jupiter.api.TestTemplate",
    "kotlin.test.Test",
)
val buildNames = setOf("build", "buildAndFail")
val abiProjects = setOf("androidProject", "androidKmpLibraryProject", "kmpWithAndroidProject", "kmpProject")
val scopeFunctions = setOf("run", "with", "let", "also", "apply")
val abiTaskNames = setOf("checkKotlinAbi", "updateKotlinAbi", "internalDumpKotlinAbi", "checkLegacyAbi", "updateLegacyAbi")

fun isAbiTaskToken(value: String): Boolean {
    val taskNameStart = value.lastIndexOf(':') + 1
    if (value.substring(taskNameStart) !in abiTaskNames) return false
    for (index in 0 until taskNameStart) {
        val character = value[index]
        if (character !in 'a'..'z' && character !in 'A'..'Z' && character !in '0'..'9' &&
            character != '_' && character != '.' && character != '-' && character != ':'
        ) return false
    }
    return true
}

enum class TestRole { TEST, BUILD_TOOLS, GRADLE }

class MetadataBudget(private var remaining: Int) {
    fun take(): Boolean {
        ProgressManager.checkCanceled()
        if (remaining == 0) return false
        remaining--
        return true
    }
}

fun KaAnnotation.tagValue(): String? =
    (arguments.singleOrNull { it.name.asString() == "value" }?.expression as? KaAnnotationValue.ConstantValue)
        ?.value?.value as? String

fun roleOfTag(value: String): Set<TestRole> = when (value) {
    buildToolsTag -> setOf(TestRole.BUILD_TOOLS)
    gradleTag -> setOf(TestRole.GRADLE)
    else -> emptySet()
}

fun KaSession.roles(
    annotation: KaAnnotation,
    file: KtFile,
    cache: MutableMap<ClassId, Set<TestRole>?>,
    budget: MetadataBudget,
): Set<TestRole>? {
    if (!budget.take()) return null
    val id = annotation.classId ?: return null
    val constructor = annotation.constructorSymbol ?: return null
    val qualified = id.asSingleFqName().asString()
    if (qualified == junitTag) return annotation.tagValue()?.let(::roleOfTag)
    if (qualified == "$federation.MustRunOnChangesInBuildToolsApi") return setOf(TestRole.BUILD_TOOLS)
    if (qualified == "$federation.MustRunOnChangesInGradle") return setOf(TestRole.GRADLE)
    if (qualified in junitTests) return setOf(TestRole.TEST)
    if (id in cache) return cache[id]
    val declaration = constructor.containingDeclaration as? KaNamedClassSymbol ?: return null
    val localKgpDeclaration = declaration.psi?.containingFile == file && id.packageFqName.asString().startsWith("$kgp.")
    if (id.shortClassName.asString() in gradleTests && (id.packageFqName.asString() == testbase || localKgpDeclaration)) {
        return setOf(TestRole.TEST).also { cache[id] = it }
    }
    val result = mutableSetOf<TestRole>()
    for (meta in declaration.annotations) {
        if (!budget.take()) return null
        val metaId = meta.classId ?: return null.also { cache[id] = null }
        val metaConstructor = meta.constructorSymbol ?: return null.also { cache[id] = null }
        val name = metaId.asSingleFqName().asString()
        if (name in junitTests) result += TestRole.TEST
        val localContractTag = localKgpDeclaration && metaId.shortClassName.asString() == "Tag" &&
            metaConstructor.containingDeclaration?.psi?.containingFile == file
        if (name == junitTag || localContractTag) {
            val value = meta.tagValue() ?: return null.also { cache[id] = null }
            result += roleOfTag(value)
        }
    }
    return result.also { cache[id] = it }
}

fun KaSession.classHasTrigger(
    symbol: KaNamedClassSymbol,
    file: KtFile,
    roleCache: MutableMap<ClassId, Set<TestRole>?>,
    triggerCache: MutableMap<ClassId, Boolean?>,
    active: MutableSet<ClassId>,
    budget: MetadataBudget,
): Boolean? {
    val id = symbol.classId ?: return null
    if (id in triggerCache) return triggerCache[id]
    if (active.size >= 32 || !budget.take()) return null
    if (!active.add(id)) return null
    val result = try {
        for (annotation in symbol.annotations) {
            val roles = roles(annotation, file, roleCache, budget) ?: return null
            if (TestRole.BUILD_TOOLS in roles) return true.also { triggerCache[id] = it }
        }
        var hasTrigger = false
        for (type in symbol.superTypes) {
            if (!budget.take()) return null
            val parent = (type as? KaClassType)?.symbol as? KaNamedClassSymbol ?: return null
            if (classHasTrigger(parent, file, roleCache, triggerCache, active, budget) ?: return null) {
                hasTrigger = true
                break
            }
        }
        hasTrigger
    } finally {
        active.remove(id)
    }
    return result.also { triggerCache[id] = it }
}

fun KaFunctionCall<*>.isExtensionOn(file: KtFile, receiverName: String): Boolean {
    val receiver = (symbol.receiverParameter?.returnType as? KaClassType)?.classId ?: return false
    if (receiver.asSingleFqName().asString() == "$testbase.$receiverName") return true
    return receiver.shortClassName.asString() == receiverName && receiver.packageFqName == file.packageFqName &&
        receiver.packageFqName.asString().startsWith("$kgp.") && symbol.psi?.containingFile == file
}

val gradleSwitches = setOf(
    "--build-cache", "--no-build-cache", "--configuration-cache", "--no-configuration-cache",
    "--configure-on-demand", "--no-configure-on-demand", "--daemon", "--no-daemon",
    "--parallel", "--no-parallel", "--offline", "--continue", "--rerun-tasks",
    "-m", "--dry-run", "-U", "--refresh-dependencies", "-s", "--stacktrace", "-S", "--full-stacktrace",
    "-q", "--quiet", "-w", "--warn", "-i", "--info", "-d", "--debug",
)
val gradleValueOptions = setOf(
    "-x", "--exclude-task", "-P", "--project-prop", "-D", "--system-prop",
    "-p", "--project-dir", "-g", "--gradle-user-home", "-I", "--init-script",
    "--console", "--warning-mode", "--max-workers", "--include-build", "--configuration-cache-problems",
)

fun KtExpression.hasAttachedGradlePropertyValue(): Boolean {
    val template = KtPsiUtil.safeDeparenthesize(this) as? KtStringTemplateExpression ?: return false
    val prefix = StringBuilder()
    for (entry in template.entries) {
        ProgressManager.checkCanceled()
        val literal = when (entry) {
            is KtLiteralStringTemplateEntry -> entry.text
            is KtEscapeStringTemplateEntry -> entry.unescapedValue
            else -> return false
        }
        val equals = literal.indexOf('=')
        if (equals < 0) {
            prefix.append(literal)
            continue
        }
        prefix.append(literal, 0, equals)
        val option = prefix.toString()
        return option == "--project-prop" || option == "--system-prop" ||
            (option.length > 2 && (option.startsWith("-P") || option.startsWith("-D")))
    }
    return false
}

fun KaSession.isAbiBuild(call: KtCallExpression, file: KtFile): Boolean {
    val resolved = call.resolveToCall()?.successfulFunctionCallOrNull() ?: return false
    val id = resolved.symbol.callableId ?: return false
    if (id.callableName.asString() !in buildNames || !resolved.isExtensionOn(file, "TestProject")) return false
    if (id.packageName.asString() != testbase && resolved.symbol.psi?.containingFile != file) return false
    val argumentMapping = resolved.valueArgumentMapping
    var expectsOptionValue = false
    for (argument in call.valueArguments) {
        ProgressManager.checkCanceled()
        val expression = argument.getArgumentExpression() ?: return false
        val parameter = argumentMapping[expression]?.symbol ?: return false
        if (!parameter.isVararg || parameter.name.asString() != "buildArguments") continue
        if (argument.getSpreadElement() != null) return false
        val value = expression.evaluate()?.value as? String
        if (value == null) {
            if (expectsOptionValue || !expression.hasAttachedGradlePropertyValue()) return false
            continue
        }
        if (expectsOptionValue) {
            if (value.startsWith('-')) return false
            expectsOptionValue = false
            continue
        }
        when {
            value in gradleSwitches -> Unit
            value in gradleValueOptions -> expectsOptionValue = true
            '=' in value && value.substringBefore('=') in gradleValueOptions -> Unit
            value.startsWith("-P") || value.startsWith("-D") -> Unit
            value.startsWith('-') -> return false
            isAbiTaskToken(value) -> return true
        }
    }
    return false
}

fun KaSession.immediateScope(lambda: KtLambdaExpression, file: KtFile, calleeNames: Set<String>): Boolean {
    val argument = lambda.parent as? KtValueArgument ?: return false
    val call = (argument.parent as? KtCallExpression)
        ?: ((argument.parent as? KtValueArgumentList)?.parent as? KtCallExpression) ?: return false
    if (call.calleeName() !in calleeNames) return false
    val resolved = call.resolveToCall()?.successfulFunctionCallOrNull() ?: return false
    val id = resolved.symbol.callableId ?: return false
    val name = id.callableName.asString()
    val parameter = resolved.valueArgumentMapping[lambda]?.symbol?.name?.asString() ?: return false
    if (id.packageName.asString() == "kotlin" && name in scopeFunctions) return parameter in setOf("block", "action")
    if (!resolved.isExtensionOn(file, "KGPBaseTest")) return false
    val container = id.packageName.asString()
    val local = resolved.symbol.psi?.containingFile == file
    return (name == "project" && parameter == "test" && (container == testbase || local)) ||
        (name in abiProjects && parameter == "configuration" && (container == "$kgp.abi.utils" || local))
}

fun KtCallExpression.calleeName(): String? = (calleeExpression as? KtNameReferenceExpression)?.getReferencedName()

fun KaSession.requestsAbiTask(
    method: KtNamedFunction,
    file: KtFile,
    buildCallees: Set<String>,
    scopeCallees: Set<String>,
): Boolean {
    var found = false
    method.bodyExpression?.accept(object : KtTreeVisitorVoid() {
        override fun visitKtElement(element: KtElement) {
            ProgressManager.checkCanceled()
            if (!found) super.visitKtElement(element)
        }

        override fun visitNamedFunction(function: KtNamedFunction) = Unit

        override fun visitClassOrObject(classOrObject: KtClassOrObject) = Unit

        override fun visitLambdaExpression(lambdaExpression: KtLambdaExpression) {
            if (!found && immediateScope(lambdaExpression, file, scopeCallees)) super.visitLambdaExpression(lambdaExpression)
        }

        override fun visitCallExpression(expression: KtCallExpression) {
            if (found) return
            if (expression.calleeName() in buildCallees && expression.valueArguments.isNotEmpty() && isAbiBuild(expression, file)) {
                found = true
            } else {
                super.visitCallExpression(expression)
            }
        }
    })
    return found
}

fun KtFile.withAliases(names: Set<String>): Set<String> = names + importDirectives.mapNotNull { directive ->
    directive.aliasName?.takeIf { directive.importedFqName?.shortName()?.asString() in names }
}

val inspectionTool = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val packageName = file.packageFqName.asString()
    if (packageName != kgp && !packageName.startsWith("$kgp.")) return@localInspection
    val testClasses = file.descendantsOfType<KtClass>().filter { suite ->
        !suite.isLocal && suite.declarations.any { it is KtNamedFunction && it.annotationEntries.isNotEmpty() && it.hasBody() }
    }.toList()
    if (testClasses.isEmpty()) return@localInspection
    val buildCallees = file.withAliases(buildNames)
    val scopeCallees = file.withAliases(abiProjects + scopeFunctions + "project")
    analyze(file) {
        val cache = mutableMapOf<ClassId, Set<TestRole>?>()
        val triggerCache = mutableMapOf<ClassId, Boolean?>()
        val active = mutableSetOf<ClassId>()
        val budget = MetadataBudget(64 + minOf(file.textLength / 16, 4096))
        for (suite in testClasses) {
            ProgressManager.checkCanceled()
            val symbol = suite.symbol as? KaNamedClassSymbol ?: continue
            if (classHasTrigger(symbol, file, cache, triggerCache, active, budget) != false) continue
            val suiteRoles = symbol.annotations.map { it to roles(it, file, cache, budget) }
            val missing = mutableListOf<KtNamedFunction>()
            var allTestsMissing = true
            for (method in suite.declarations.filterIsInstance<KtNamedFunction>()) {
                if (method.annotationEntries.isEmpty() || !method.hasBody()) continue
                val methodRoles = method.symbol.annotations.map { roles(it, file, cache, budget) }
                if (methodRoles.any { it == null }) {
                    allTestsMissing = false
                    continue
                }
                val knownRoles = methodRoles.filterNotNull().flatten()
                if (TestRole.TEST !in knownRoles) continue
                if (TestRole.BUILD_TOOLS in knownRoles || !requestsAbiTask(method, file, buildCallees, scopeCallees)) {
                    allTestsMissing = false
                } else {
                    missing += method
                }
            }
            val gradleTrigger = suiteRoles.firstOrNull { (_, roles) -> roles?.contains(TestRole.GRADLE) == true }
                ?.first?.psi as? KtAnnotationEntry
            if (missing.isNotEmpty() && allTestsMissing && gradleTrigger != null) {
                inspection.registerProblem(gradleTrigger, "Tests in this class request Kotlin ABI tasks without a Build Tools API change trigger")
            } else {
                for (method in missing) {
                    val anchor = method.nameIdentifier ?: continue
                    inspection.registerProblem(anchor, "Test requests a Kotlin ABI task without a Build Tools API change trigger")
                }
            }
        }
    }
}

listOf(
    InspectionKts(
        id = "abi-validation-tests-need-build-tools-api-change-trigger",
        name = "Kotlin ABI Gradle test without a Build Tools API change trigger",
        htmlDescription = """
            <p>Reports Kotlin Gradle plugin integration tests that explicitly request a Kotlin ABI task with
            the test build DSL but have no recognized Build Tools API change trigger. Requesting an ABI task
            exercises functionality that depends on the Build Tools API; the Gradle change trigger alone does
            not select the test for Build Tools API changes.</p>
            <p>Add <code>@MustRunOnChangesInBuildToolsApi</code> to the test method or the test class, as appropriate.</p>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
        localTool = inspectionTool,
    ),
)
