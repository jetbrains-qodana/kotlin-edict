import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiMethod
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.*

val kgp = "org.jetbrains.kotlin.gradle"
val servicePackage = "org.jetbrains.kotlin.internal.compilerRunner.native"
val nativeExecutable = "$kgp.dsl.AbstractKotlinNativeBinaryContainer.executable"
val serviceQueries = setOf("$kgp.util.maxParallelUsagesOf", "$kgp.util.isParallelismLimitServiceRegistered")
val serviceQueryNames = serviceQueries.map { it.substringAfterLast('.') }.toSet()
val equalityAssertions = setOf("kotlin.test.assertEquals", "kotlin.test.assertTrue", "kotlin.test.assertFalse", "kotlin.test.assertNull", "kotlin.test.assertNotNull")
val assertionNames = equalityAssertions.map { it.substringAfterLast('.') }.toSet()

fun KtExpression.asCall(): KtCallExpression? = when (this) {
    is KtCallExpression -> this
    is KtDotQualifiedExpression -> selectorExpression as? KtCallExpression
    else -> null
}

fun KtCallExpression.calleeName(): String? = (calleeExpression as? KtNameReferenceExpression)?.getReferencedName()

fun KtCallExpression.resolveCallee(): PsiElement? = (calleeExpression as? KtNameReferenceExpression)?.mainReference?.resolve()

fun KtCallExpression.declaration(): KtNamedFunction? = resolveCallee() as? KtNamedFunction

fun KtCallExpression.resolvesTo(fqName: String): Boolean =
    calleeName() == fqName.substringAfterLast('.') && declaration()?.fqName?.asString() == fqName

fun KtCallExpression.lambdaBody(): KtBlockExpression? =
    (valueArguments.lastOrNull()?.getArgumentExpression() as? KtLambdaExpression)?.bodyExpression

fun KtNamedFunction.isPrivateHelper(file: PsiElement): Boolean =
    containingFile == file && hasModifier(KtTokens.PRIVATE_KEYWORD) && !isLocal

fun KtNamedFunction.receiverClass(): PsiElement? =
    (receiverTypeReference?.typeElement as? KtUserType)?.referenceExpression?.mainReference?.resolve()

fun KtNameReferenceExpression.isResolved(): Boolean = mainReference.resolve() != null

fun executableInConfiguration(config: KtCallExpression): KtCallExpression? {
    val target = config.lambdaBody()?.statements?.singleOrNull() as? KtCallExpression ?: return null
    val statement = target.lambdaBody()?.statements?.singleOrNull() as? KtDotQualifiedExpression ?: return null
    val executable = statement.asCall() ?: return null
    if (executable.valueArguments.isNotEmpty() || !executable.resolvesTo(nativeExecutable)) return null
    val binaries = statement.receiverExpression as? KtNameReferenceExpression ?: return null
    if (binaries.getReferencedName() != "binaries" || !binaries.isResolved()) return null
    if (config.declaration() == null || target.declaration() == null) return null
    return executable
}

fun KtCallExpression.isProjectEvaluation(): Boolean {
    if (calleeName() != "evaluate" || valueArguments.isNotEmpty()) return false
    val method = resolveCallee() as? PsiMethod ?: return false
    return method.containingClass?.qualifiedName == "org.gradle.api.internal.project.ProjectInternal"
}

fun KtExpression.isNativeTaskEnumeration(): Boolean {
    val toList = this as? KtDotQualifiedExpression ?: return false
    val withType = toList.receiverExpression as? KtDotQualifiedExpression ?: return false
    val tasks = withType.receiverExpression as? KtNameReferenceExpression ?: return false
    if (tasks.getReferencedName() != "tasks") return false
    val collect = toList.asCall()?.takeIf { it.calleeName() == "toList" && it.valueArguments.isEmpty() } ?: return false
    val call = withType.asCall()?.takeIf { it.calleeName() == "withType" } ?: return false
    val arg = call.valueArguments.singleOrNull()?.getArgumentExpression() as? KtDotQualifiedExpression ?: return false
    val task = (arg.receiverExpression as? KtClassLiteralExpression)?.receiverExpression as? KtNameReferenceExpression ?: return false
    if (!arg.reads("java") || !collect.resolvesTo("kotlin.collections.toList") || !tasks.isResolved()) return false
    val method = call.resolveCallee() as? PsiMethod ?: return false
    if (method.containingClass?.qualifiedName?.startsWith("org.gradle.api.") != true) return false
    val taskClass = task.mainReference.resolve() as? KtClass ?: return false
    return taskClass.fqName?.asString() in setOf("$kgp.tasks.KotlinNativeCompile", "$kgp.tasks.KotlinNativeLink")
}

fun evaluationHelper(function: KtNamedFunction): Boolean {
    val statements = function.bodyBlockExpression?.statements ?: return false
    val returned = (statements.lastOrNull() as? KtReturnExpression)?.returnedExpression as? KtThisExpression ?: return false
    if ((statements.firstOrNull() as? KtCallExpression)?.isProjectEvaluation() != true) return false
    val label = returned.getTargetLabel()
    if (label != null && label.mainReference.resolve() != function) return false
    if (function.receiverClass() == null) return false
    return statements.size >= 2 && statements.drop(1).dropLast(1).all { it.isNativeTaskEnumeration() }
}

fun functionalFixture(function: KtNamedFunction, evaluations: MutableMap<KtNamedFunction, Boolean>): KtCallExpression? {
    if (function.receiverTypeReference != null) return null
    val statements = function.bodyBlockExpression?.statements ?: return null
    val project = statements.firstOrNull() as? KtProperty ?: return null
    val builder = project.initializer as? KtCallExpression ?: return null
    if (!builder.resolvesTo("$kgp.util.buildProjectWithMPP")) return null
    val beforePlugin = builder.valueArguments.singleOrNull { it.getArgumentName()?.asName?.asString() == "preApplyCode" }
        ?.getArgumentExpression() as? KtLambdaExpression ?: return null
    if (beforePlugin.bodyExpression?.statements.orEmpty().none {
            it.asCall()?.resolvesTo("$servicePackage.KotlinNativeSettingsDslImpl.registerParallelismLimitServices") == true
        }) return null
    val configuration = builder.lambdaBody()?.statements?.singleOrNull() as? KtCallExpression ?: return null
    if (!configuration.resolvesTo("$kgp.util.kotlin")) return null
    val executable = executableInConfiguration(configuration) ?: return null
    val returned = (statements.lastOrNull() as? KtReturnExpression)?.returnedExpression ?: return null
    if (statements.size == 3) {
        val evaluation = statements[1] as? KtDotQualifiedExpression ?: return null
        val receiver = evaluation.receiverExpression as? KtNameReferenceExpression ?: return null
        val result = returned as? KtNameReferenceExpression ?: return null
        return executable.takeIf {
            evaluation.asCall()?.isProjectEvaluation() == true &&
                receiver.mainReference.resolve() == project && result.mainReference.resolve() == project
        }
    }
    if (statements.size != 2 || returned !is KtDotQualifiedExpression) return null
    val receiver = returned.receiverExpression as? KtNameReferenceExpression ?: return null
    val evaluation = returned.asCall()?.takeIf { it.valueArguments.isEmpty() }?.declaration()
        ?.takeIf { it.isPrivateHelper(function.containingFile) } ?: return null
    if (receiver.mainReference.resolve() != project) return null
    return executable.takeIf { evaluations.getOrPut(evaluation) { evaluationHelper(evaluation) } }
}

fun KtExpression.isLiteral(): Boolean = this is KtConstantExpression ||
    (this is KtStringTemplateExpression && !hasInterpolation())

fun functionalAssertionReceiver(expression: KtExpression): KtExpression? {
    val assertion = expression.asCall() ?: return null
    if (assertion.calleeName() !in assertionNames) return null
    val arguments = assertion.valueArguments.map { it.getArgumentExpression() ?: return null }
    val actual = arguments.filterNot { it.isLiteral() }.singleOrNull() as? KtDotQualifiedExpression ?: return null
    val query = actual.asCall() ?: return null
    if (query.calleeName() !in serviceQueryNames || query.valueArguments.isNotEmpty()) return null
    return actual.receiverExpression.takeIf {
        assertion.declaration()?.fqName?.asString() in equalityAssertions && serviceQueries.any { query.resolvesTo(it) }
    }
}

fun functionalConsumerCalls(block: KtBlockExpression, fixtures: Set<KtNamedFunction>): Set<KtCallExpression> {
    val test = block.parent as? KtNamedFunction ?: return emptySet()
    if (test.annotationEntries.none {
            it.shortName?.asString() == "Test" && it.calleeExpression?.constructorReferenceExpression?.mainReference?.resolve() != null
        }) return emptySet()
    val statements = block.statements
    val local = statements.firstOrNull() as? KtProperty
    if (local != null) {
        val initializer = local.initializer as? KtCallExpression ?: return emptySet()
        if (statements.size <= 1) return emptySet()
        for (statement in statements.drop(1)) {
            ProgressManager.checkCanceled()
            val receiver = functionalAssertionReceiver(statement) as? KtNameReferenceExpression ?: return emptySet()
            if (receiver.mainReference.resolve() != local) return emptySet()
        }
        return setOf(initializer)
    }
    val calls = mutableSetOf<KtCallExpression>()
    for (statement in statements) {
        ProgressManager.checkCanceled()
        val receiver = functionalAssertionReceiver(statement) as? KtCallExpression ?: return emptySet()
        if (receiver.declaration() !in fixtures) return emptySet()
        calls.add(receiver)
    }
    return calls
}

fun isFunctionalConsumer(
    reference: KtNameReferenceExpression,
    fixtures: Set<KtNamedFunction>,
    consumers: MutableMap<KtBlockExpression, Set<KtCallExpression>>,
): Boolean {
    val call = reference.parent as? KtCallExpression ?: return false
    if (call.calleeExpression != reference) return false
    val parent = call.parent
    val block = when (parent) {
        is KtProperty -> parent.parent as? KtBlockExpression
        is KtDotQualifiedExpression -> {
            if (parent.receiverExpression != call) return false
            val argument = parent.parent as? KtValueArgument ?: return false
            val arguments = argument.parent as? KtValueArgumentList ?: return false
            val assertion = arguments.parent as? KtCallExpression ?: return false
            val qualified = assertion.parent as? KtDotQualifiedExpression
            if (qualified?.selectorExpression == assertion) qualified.parent as? KtBlockExpression
            else assertion.parent as? KtBlockExpression
        }
        else -> null
    } ?: return false
    return call in consumers.getOrPut(block) { functionalConsumerCalls(block, fixtures) }
}

fun integrationSetup(function: KtNamedFunction): Boolean {
    val statements = function.bodyBlockExpression?.statements ?: return false
    val injection = statements.lastOrNull()?.asCall() ?: return false
    if (injection.calleeName() != "buildScriptInjection" || injection.declaration() == null) return false
    if (statements.dropLast(1).any {
            val call = it.asCall()
            call?.calleeName() != "plugins" || call.declaration() == null
        }) return false
    val configuration = injection.lambdaBody()?.statements?.singleOrNull()?.asCall() ?: return false
    if (configuration.calleeName() != "applyMultiplatform") return false
    return executableInConfiguration(configuration) != null
}

fun KtQualifiedExpression.reads(property: String): Boolean {
    val reference = selectorExpression as? KtNameReferenceExpression ?: return false
    return reference.getReferencedName() == property && reference.mainReference.resolve() != null
}

fun isRegistrationLookup(expression: KtExpression?): Boolean {
    val lookup = expression as? KtDotQualifiedExpression ?: return false
    val selector = lookup.asCall() ?: return false
    val name = selector.valueArguments.singleOrNull()?.getArgumentExpression() as? KtCallExpression ?: return false
    if (selector.calleeName() != "findByName" || !name.resolvesTo("$servicePackage.parallelismLimitServiceName")) return false
    val lookupMethod = selector.resolveCallee() as? PsiMethod ?: return false
    if (lookupMethod.containingClass?.qualifiedName?.startsWith("org.gradle.api.") != true) return false
    val registrations = lookup.receiverExpression as? KtDotQualifiedExpression ?: return false
    val services = registrations.receiverExpression as? KtDotQualifiedExpression ?: return false
    val gradle = services.receiverExpression as? KtDotQualifiedExpression ?: return false
    return registrations.reads("registrations") && services.reads("sharedServices") && gradle.reads("gradle")
}

fun KtExpression?.isNullLiteral(): Boolean = this is KtConstantExpression && textMatches("null")

fun isRegistrationRead(expression: KtExpression?): Boolean {
    if (expression is KtBinaryExpression) {
        if (expression.operationToken != KtTokens.EQEQ && expression.operationToken != KtTokens.EXCLEQ) return false
        val left = expression.left
        val right = expression.right
        return when {
            right.isNullLiteral() -> isRegistrationLookup(left)
            left.isNullLiteral() -> isRegistrationLookup(right)
            else -> false
        }
    }
    val usage = expression as? KtSafeQualifiedExpression ?: return false
    val limit = usage.receiverExpression as? KtSafeQualifiedExpression ?: return false
    return usage.reads("orNull") && limit.reads("maxParallelUsages") && isRegistrationLookup(limit.receiverExpression)
}

fun Char.isTaskWordChar(): Boolean = this in 'A'..'Z' || this in 'a'..'z' || this in '0'..'9' || this == '_'

fun isExecutableLinkTask(path: String): Boolean {
    val lastColon = path.lastIndexOf(':')
    val task = path.substring(lastColon + 1)
    if (!task.startsWith("link") || !task.all { it.isTaskWordChar() }) return false
    val marker = "Executable"
    val markerIndex = task.indexOf(marker, startIndex = "link".length)
    if (markerIndex < 0 || markerIndex + marker.length == task.length) return false
    return (0 until lastColon).all { index ->
        val char = path[index]
        char.isTaskWordChar() || char == ':' || char == '.' || char == '-'
    }
}

fun KtExpression.plainString(): String? =
    (this as? KtStringTemplateExpression)?.takeUnless { it.hasInterpolation() }?.entries?.joinToString("") { it.text }

fun integrationRead(function: KtNamedFunction): Boolean {
    val build = function.bodyExpression as? KtDotQualifiedExpression ?: return false
    val run = build.asCall() ?: return false
    val inject = build.receiverExpression as? KtCallExpression ?: return false
    if (run.calleeName() != "buildAndReturn" || inject.calleeName() != "buildScriptReturn") return false
    val args = run.valueArguments
    val task = args.firstOrNull()?.getArgumentExpression()?.plainString() ?: return false
    if (!isExecutableLinkTask(task) || args.any { it.getArgumentName() != null } ||
        args.none { it.getArgumentExpression()?.plainString() in setOf("--dry-run", "-m") }) return false
    if (args.drop(1).any {
            val argument = it.getArgumentExpression() ?: return false
            val literal = argument.plainString()
            when {
                literal != null -> literal in setOf("--dry-run", "-m") || literal.startsWith("-P")
                it.getSpreadElement() != null && argument is KtNameReferenceExpression ->
                    (argument.mainReference.resolve() as? KtParameter)?.isVarArg == true
                else -> false
            }.not()
        }) return false
    val statements = inject.lambdaBody()?.statements ?: return false
    if (statements.size !in 1..2 || run.declaration() == null || inject.declaration() == null) return false
    if (statements.size == 1) return isRegistrationRead(statements.single())
    if (statements.size != 2) return false
    val reader = statements.first() as? KtNamedFunction ?: return false
    if (!isRegistrationRead(reader.bodyExpression)) return false
    val returned = statements.last() as? KtCallExpression ?: return false
    if (!returned.resolvesTo("kotlin.collections.listOf")) return false
    return returned.valueArguments.isNotEmpty() && returned.valueArguments.all {
        (it.getArgumentExpression() as? KtCallExpression)?.declaration() == reader
    }
}

fun integrationSettings(function: KtNamedFunction): Boolean {
    val statements = function.bodyBlockExpression?.statements ?: return false
    val settings = statements.lastOrNull()?.asCall() ?: return false
    return settings.calleeName() == "settingsBuildScriptInjection" && settings.declaration() != null &&
        statements.dropLast(1).all {
            val call = it.asCall()
            call?.calleeName() == "addEcosystemPluginToBuildScriptCompilationClasspath" && call.declaration() != null
        }
}

val inspection = localInspection { file, problems ->
    val functional = mutableMapOf<KtNamedFunction, KtCallExpression>()
    val evaluations = mutableMapOf<KtNamedFunction, Boolean>()
    val integrationSetupCache = mutableMapOf<KtNamedFunction, Boolean>()
    val integrationReadCache = mutableMapOf<KtNamedFunction, Boolean>()
    val integrationSettingsCache = mutableMapOf<KtNamedFunction, Boolean>()
    file.descendantsOfType<KtNamedFunction>().forEach { function ->
        ProgressManager.checkCanceled()
        if (function.isPrivateHelper(file)) functionalFixture(function, evaluations)?.let { functional[function] = it }
    }

    val fixtureNames = functional.keys.mapNotNull { it.name }.toSet()
    val used = mutableSetOf<KtNamedFunction>()
    val rejected = mutableSetOf<KtNamedFunction>()
    val unresolvedNames = mutableSetOf<String>()
    val consumers = mutableMapOf<KtBlockExpression, Set<KtCallExpression>>()
    file.descendantsOfType<KtNameReferenceExpression>().forEach { reference ->
        ProgressManager.checkCanceled()
        val name = reference.getReferencedName()
        if (name !in fixtureNames) return@forEach
        val declaration = reference.mainReference.resolve()
        if (declaration == null) unresolvedNames.add(name)
        else if (declaration is KtNamedFunction && declaration in functional) {
            if (isFunctionalConsumer(reference, functional.keys, consumers)) used.add(declaration) else rejected.add(declaration)
        }
    }
    for (fixture in used - rejected) {
        if (fixture.name in unresolvedNames) continue
        problems.registerProblem(functional.getValue(fixture), "Consider omitting the Native executable from this shared-service registration fixture")
    }

    file.descendantsOfType<KtCallExpression>().forEach candidate@{ project ->
        ProgressManager.checkCanceled()
        if (project.calleeName() != "project") return@candidate
        val statements = project.lambdaBody()?.statements ?: return@candidate
        if (statements.size < 2) return@candidate
        val assertion = statements.last() as? KtCallExpression ?: return@candidate
        if (!assertion.resolvesTo("kotlin.test.assertEquals")) return@candidate
        val read = assertion.valueArguments.getOrNull(1)?.getArgumentExpression() as? KtCallExpression ?: return@candidate
        if (assertion.valueArguments.withIndex().any { (index, argument) ->
                if (index == 1) return@any false
                val expected = argument.getArgumentExpression() ?: return@any true
                if (expected.isLiteral()) return@any false
                val list = expected as? KtCallExpression ?: return@any true
                !list.resolvesTo("kotlin.collections.listOf") || list.valueArguments.any { it.getArgumentExpression()?.isLiteral() != true }
            }) return@candidate
        val reader = read.declaration()?.takeIf { it.isPrivateHelper(file) } ?: return@candidate
        val receiver = reader.receiverClass() ?: return@candidate
        if (!integrationReadCache.getOrPut(reader) { integrationRead(reader) } || project.declaration() == null) return@candidate
        val setups = mutableListOf<KtCallExpression>()
        for (statement in statements.dropLast(1)) {
            val call = statement as? KtCallExpression ?: return@candidate
            val helper = call.declaration()?.takeIf { it.isPrivateHelper(file) && it.receiverClass() == receiver } ?: return@candidate
            if (integrationSetupCache.getOrPut(helper) { integrationSetup(helper) }) setups.add(call)
            else if (!integrationSettingsCache.getOrPut(helper) { integrationSettings(helper) }) return@candidate
        }
        for (setup in setups) {
            problems.registerProblem(setup, "Consider using an evaluation task instead of configuring a Native executable for this shared-service registration check")
        }
    }
}

listOf(
    InspectionKts(
        id = "unnecessary-native-executable-in-worker-limit-test",
        language = "kotlin",
        localTool = inspection,
        name = "Native executable setup in a worker-limit registration test",
        htmlDescription = """
            <p>Reports Native executable setup in Gradle tests whose recognized assertions read shared-service worker limits
            or registration status. These values can be inspected during project evaluation. In a build-script-return test,
            consider replacing a dry-run executable link task with an evaluation task such as <code>tasks</code>.</p>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
