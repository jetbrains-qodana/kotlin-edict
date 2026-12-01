import com.intellij.openapi.progress.ProgressManager
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.components.*
import org.jetbrains.kotlin.analysis.api.resolution.*
import org.jetbrains.kotlin.analysis.api.symbols.KaCallableSymbol
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.psi.*

val abiPackage = "org.jetbrains.kotlin.gradle.abi"
val testDsl = "org.jetbrains.kotlin.gradle.testbase"
val abiDsl = "org.jetbrains.kotlin.gradle.dsl.abi"
val relativePathSegment = Regex("[A-Za-z0-9_-]+")

fun String.isSafeFixtureSuffix(): Boolean =
    isEmpty() || split('/').all { relativePathSegment.matches(it) }

fun KtCallExpression.calleeName(): String? = (calleeExpression as? KtNameReferenceExpression)?.getReferencedName()

fun KtCallExpression.resolvedCallId(): String? = analyze(this) {
    val call = (resolveToCall() as? KaSuccessCallInfo)?.call as? KaFunctionCall<*> ?: return@analyze null
    call.symbol.callableId?.asSingleFqName()?.asString()
}

fun KtNameReferenceExpression.resolvedReferenceId(): String? = analyze(this) {
    (mainReference.resolveToSymbol() as? KaCallableSymbol)?.callableId?.asSingleFqName()?.asString()
}

fun KtExpression?.constantString(): String? {
    val expression = this ?: return null
    return analyze(expression) { expression.evaluate()?.value as? String }
}

fun KtCallExpression.singleLambda(): KtLambdaExpression? =
    valueArguments.singleOrNull()?.getArgumentExpression() as? KtLambdaExpression

enum class BaseFixture { JVM, MULTIPLATFORM }

data class ProjectSetup(val project: KtCallExpression, val projectBlock: KtLambdaExpression?, val run: KtCallExpression?) {
    fun baseFixture(): BaseFixture? {
        val arguments = analyze(project) {
            val call = (project.resolveToCall() as? KaSuccessCallInfo)?.call as? KaFunctionCall<*> ?: return@analyze null
            if (call.symbol.callableId?.asSingleFqName()?.asString() != "$testDsl.project") return@analyze null
            call.valueArgumentMapping.entries.associate { it.value.symbol.name.asString() to it.key }
        } ?: return null
        val required = if (projectBlock == null) setOf("projectName", "gradleVersion") else setOf("projectName", "gradleVersion", "test")
        if (arguments.keys - "projectPathAdditionalSuffix" != required || arguments["test"] != projectBlock) return null
        if (arguments.size != project.valueArguments.size) return null
        val suffix = arguments["projectPathAdditionalSuffix"]
        if (suffix != null) {
            val value = suffix.constantString() ?: return null
            if (!value.isSafeFixtureSuffix()) return null
        }
        val fixture = when (arguments["projectName"].constantString()) {
            "base-kotlin-jvm-library" -> BaseFixture.JVM
            "base-kotlin-multiplatform-library" -> BaseFixture.MULTIPLATFORM
            else -> return null
        }
        return if (run == null || run.resolvedCallId() == "kotlin.run") fixture else null
    }
}

fun KtLambdaExpression.projectSetup(): ProjectSetup? {
    val argument = parent as? KtValueArgument ?: return null
    val call = (argument.parent as? KtCallExpression)
        ?: ((argument.parent as? KtValueArgumentList)?.parent as? KtCallExpression)
        ?: return null
    if (call.calleeName() == "project" && call.valueArguments.size in 3..4 && call.parent !is KtQualifiedExpression) {
        return ProjectSetup(call, this, null)
    }
    if (call.calleeName() != "run" || call.singleLambda() != this) return null
    val scope = call.parent as? KtDotQualifiedExpression ?: return null
    if (scope.selectorExpression != call) return null
    val project = scope.receiverExpression as? KtCallExpression ?: return null
    if (project.calleeName() != "project" || project.valueArguments.size !in 2..3) return null
    return ProjectSetup(project, null, call)
}

data class MavenSetup(
    val abi: KtCallExpression,
    val property: KtNameReferenceExpression,
    val setter: KtCallExpression,
    val source: KtNameReferenceExpression,
) {
    fun usesMavenBinaries(): Boolean = abi.resolvedCallId() == "$abiPackage.utils.abiValidation" &&
        property.resolvedReferenceId() == "$abiDsl.AbiValidationExtension.binariesSource" &&
        setter.resolvedCallId() == "org.gradle.api.provider.Property.set" &&
        source.resolvedReferenceId() == "$abiDsl.BinariesSource.MAVEN_PUBLICATIONS"
}

fun KtCallExpression.mavenSetup(): MavenSetup? {
    if (calleeName() != "abiValidation") return null
    val body = singleLambda()?.bodyExpression ?: return null
    val setter = body.statements.singleOrNull() as? KtDotQualifiedExpression ?: return null
    val property = setter.receiverExpression as? KtNameReferenceExpression ?: return null
    val call = setter.selectorExpression as? KtCallExpression ?: return null
    val value = call.valueArguments.singleOrNull()?.getArgumentExpression() ?: return null
    val source = ((value as? KtDotQualifiedExpression)?.selectorExpression ?: value) as? KtNameReferenceExpression ?: return null
    if (property.getReferencedName() != "binariesSource" || call.calleeName() != "set" || source.getReferencedName() != "MAVEN_PUBLICATIONS") return null
    return MavenSetup(this, property, call, source)
}

val supportedTargets = setOf("jvm", "linuxX64")
val simpleTargetName = Regex("[A-Za-z][A-Za-z0-9_]*")
val reservedTargetNames = setOf("common", "metadata")

fun KtCallExpression.resolvedTargetName(): String? {
    val preset = calleeName() ?: return null
    val arguments = analyze(this) {
        val call = (resolveToCall() as? KaSuccessCallInfo)?.call as? KaFunctionCall<*> ?: return@analyze null
        val id = call.symbol.callableId?.asSingleFqName()?.asString()
        if (id != "org.jetbrains.kotlin.gradle.dsl.KotlinTargetContainerWithPresetFunctions.$preset" &&
            id != "org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension.$preset") return@analyze null
        call.valueArgumentMapping
            .takeIf { it.size == valueArguments.size && it.values.all { parameter -> parameter.symbol.name.asString() == "name" } }
            ?.keys?.toList()
    } ?: return null
    if (arguments.isEmpty()) return preset
    val name = arguments.singleOrNull().constantString() ?: return null
    return name.takeIf { simpleTargetName.matches(it) && it.lowercase() !in reservedTargetNames }
}

data class TargetSetup(
    val injection: KtCallExpression,
    val with: KtCallExpression,
    val receiver: KtNameReferenceExpression,
    val targets: List<KtCallExpression>,
) {
    fun collectTargetNames(names: MutableSet<String>): Boolean {
        if (injection.resolvedCallId() != "$testDsl.buildScriptInjection" || with.resolvedCallId() != "kotlin.with" ||
            receiver.resolvedReferenceId() != "$testDsl.GradleProjectBuildScriptInjectionContext.kotlinMultiplatform") return false
        return targets.all { target ->
            ProgressManager.checkCanceled()
            val name = target.resolvedTargetName() ?: return@all false
            names.add(name.lowercase())
        }
    }
}

fun KtCallExpression.targetSetup(): TargetSetup? {
    if (calleeName() != "buildScriptInjection") return null
    val with = singleLambda()?.bodyExpression?.statements?.singleOrNull() as? KtCallExpression ?: return null
    if (with.calleeName() != "with" || with.valueArguments.size != 2) return null
    val receiver = with.valueArguments[0].getArgumentExpression() as? KtNameReferenceExpression ?: return null
    if (receiver.getReferencedName() != "kotlinMultiplatform") return null
    val targets = (with.valueArguments[1].getArgumentExpression() as? KtLambdaExpression)?.bodyExpression?.statements ?: return null
    val targetCalls = targets.map { statement ->
        ProgressManager.checkCanceled()
        val call = statement as? KtCallExpression ?: return null
        if (call.valueArguments.size > 1 || call.calleeName() !in supportedTargets) return null
        val nameArgument = call.valueArguments.singleOrNull()
        if (nameArgument?.getSpreadElement() != null || nameArgument?.getArgumentExpression() is KtLambdaExpression) return null
        call
    }
    return TargetSetup(this, with, receiver, targetCalls)
}

val inspection = localInspection { psiFile, inspection ->
    candidateBlocks@ for (block in psiFile.descendantsOfType<KtBlockExpression>()) {
        ProgressManager.checkCanceled()
        val lambda = (block.parent as? KtFunctionLiteral)?.parent as? KtLambdaExpression ?: continue
        val project = lambda.projectSetup() ?: continue
        val calls = block.statements.takeWhile { it is KtCallExpression }.filterIsInstance<KtCallExpression>()
        val buildIndex = calls.indexOfFirst { it.calleeName() == "buildAndFail" }
        if (buildIndex < 1) continue
        val build = calls[buildIndex]
        val taskArgument = build.valueArguments.singleOrNull() ?: continue
        if (taskArgument.isNamed() || taskArgument.getSpreadElement() != null) continue
        val maven = calls[buildIndex - 1].mavenSetup() ?: continue
        val targetSetups = mutableListOf<TargetSetup>()
        for (index in 0 until buildIndex - 1) {
            ProgressManager.checkCanceled()
            targetSetups.add(calls[index].targetSetup() ?: continue@candidateBlocks)
        }
        if (targetSetups.isNotEmpty() && targetSetups.none { setup -> setup.targets.any { it.calleeName() == "jvm" } }) continue
        val task = taskArgument.getArgumentExpression().constantString() ?: continue
        if (task != "updateKotlinAbi" && task != ":updateKotlinAbi") continue
        val fixture = project.baseFixture() ?: continue
        when (fixture) {
            BaseFixture.JVM -> if (targetSetups.isNotEmpty()) continue@candidateBlocks
            BaseFixture.MULTIPLATFORM -> {
                val targetNames = mutableSetOf<String>()
                if (targetSetups.isEmpty() || targetSetups.any { !it.collectTargetNames(targetNames) }) continue@candidateBlocks
            }
        }
        if (!maven.usesMavenBinaries() || build.resolvedCallId() != "$testDsl.buildAndFail") continue
        inspection.registerProblem(
            build.calleeExpression ?: continue,
            "Expect a successful ABI update and assert AbiValidationNoPublishPlugin instead of expecting a build failure",
        )
    }
}

listOf(
    InspectionKts(
        id = "gradle-abi-missing-publishing-plugin-test-expects-failure",
        language = "kotlin",
        localTool = inspection,
        name = "Gradle ABI test expects failure for missing Maven publishing plugin",
        htmlDescription = """
            <html><body>
            Reports a bare <code>buildAndFail</code> for <code>updateKotlinAbi</code> when a base Kotlin
            JVM or multiplatform fixture is directly configured to use Maven publications without adding
            a publishing plugin. These base fixtures do not apply the plugin; supported setup before the ABI
            configuration only declares Kotlin targets. The missing plugin produces the non-fatal
            <code>AbiValidationNoPublishPlugin</code> diagnostic. Use <code>build</code> and assert this diagnostic.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
