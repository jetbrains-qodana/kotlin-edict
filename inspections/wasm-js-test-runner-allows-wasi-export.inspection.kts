import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.components.evaluate
import org.jetbrains.kotlin.analysis.api.components.expressionType
import org.jetbrains.kotlin.analysis.api.components.resolveToCall
import org.jetbrains.kotlin.analysis.api.components.resolveToSymbol
import org.jetbrains.kotlin.analysis.api.resolution.singleFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaEnumEntrySymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaPropertySymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaValueParameterSymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.*

val jsTargetPackage = "org.jetbrains.kotlin.gradle.targets.js"
val jsTestFramework = "$jsTargetPackage.testing.KotlinJsTestFramework"
val launcherWriterName = "writeWasmUnitTestRunner"
val interpolationMarker = '\u0000'
val namespaceImport = Regex(
    """^[ \t]*import[ \t]+\*[ \t]+as[ \t]+([A-Za-z_${'$'}][\w${'$'}]*)[ \t]+from[ \t]+(['"])(?:\.{1,2}/)[^'"\r\n]*\2[ \t]*(?:;[ \t]*)?\r?$""",
    RegexOption.MULTILINE,
)
val dynamicNamespaceImport = Regex(
    """^[ \t]*const[ \t]+([A-Za-z_${'$'}][\w${'$'}]*)[ \t]*=[ \t]*await[ \t]+import[ \t]*\([ \t]*(['"])(?:\.{1,2}/)[^'"\r\n]*\2[ \t]*\)[ \t]*(?:;[ \t]*)?\r?$""",
    RegexOption.MULTILINE,
)
val optionalEntryCall = Regex(
    """^[ \t]*([A-Za-z_${'$'}][\w${'$'}]*)[ \t]*\[[ \t]*(['"])(\x00)\2[ \t]*\][ \t]*\?\.\([ \t]*\)[ \t]*(?:;[ \t]*)?\r?$""",
    RegexOption.MULTILINE,
)

fun KtExpression.directName(): KtNameReferenceExpression? = when (this) {
    is KtNameReferenceExpression -> this
    is KtDotQualifiedExpression -> selectorExpression as? KtNameReferenceExpression
    else -> null
}

fun inJsTargetPackage(packageName: String) =
    packageName == jsTargetPackage || packageName.startsWith("$jsTargetPackage.")

fun KtExpression.singleResult(): KtExpression? =
    if (this is KtBlockExpression) statements.singleOrNull() else this

fun wasiName(expression: KtExpression?): KtNameReferenceExpression? =
    expression?.directName()?.takeIf { it.getReferencedName() == "WASI" }

fun runnerOwner(call: KtCallExpression): KtClass? {
    val qualified = call.parent as? KtDotQualifiedExpression
    val invocation = qualified?.takeIf { it.selectorExpression == call } ?: call
    val statement = when (val parent = invocation.parent) {
        is KtProperty -> parent.takeIf { it.initializer == invocation } ?: return null
        is KtReturnExpression -> parent.takeIf { it.returnedExpression == invocation } ?: return null
        else -> invocation
    }
    val function = when (val parent = statement.parent) {
        is KtBlockExpression -> (parent.parent as? KtNamedFunction)?.takeIf { it.bodyExpression == parent }
        is KtNamedFunction -> parent.takeIf { it.bodyExpression == statement }
        else -> null
    } ?: return null
    return (function.parent as? KtClassBody)?.parent as? KtClass
}

fun verifiedWasiExport(
    selection: KtExpression,
    subject: KtExpression,
    condition: KtNameReferenceExpression,
    branch: KtExpression,
    jsRunnerOwners: MutableMap<KtClass, Boolean>,
): KtExpression? {
    val export = branch.singleResult() ?: return null
    val argument = selection.parent as? KtValueArgument
    val launcherCall = if (argument != null) {
        if (argument.getArgumentExpression() != selection) return null
        ((argument.parent as? KtValueArgumentList)?.parent as? KtCallExpression)
            ?.takeIf { it.calleeExpression?.directName()?.getReferencedName() == launcherWriterName }
            ?: return null
    } else {
        null
    }
    val owner = if (launcherCall != null) {
        runnerOwner(launcherCall)
    } else {
        val property = selection.parent as? KtProperty ?: return null
        if (property.initializer != selection) return null
        (property.parent as? KtClassBody)?.parent as? KtClass
    } ?: return null
    return analyze(selection) {
        val targetType = (subject.expressionType as? KaClassType)?.classId ?: return@analyze null
        if (targetType.shortClassName.asString() != "KotlinWasmTargetType" ||
            !inJsTargetPackage(targetType.packageFqName.asString())
        ) return@analyze null
        val targetEntry = (condition.mainReference.resolveToSymbol() as? KaEnumEntrySymbol)?.callableId ?: return@analyze null
        if (targetEntry.classId != targetType || targetEntry.callableName.asString() != "WASI" ||
            export.evaluate()?.value != "startunittests"
        ) return@analyze null
        if (launcherCall != null) {
            val writer = launcherCall.resolveToCall()?.singleFunctionCallOrNull()?.symbol?.callableId ?: return@analyze null
            if (writer.classId != null || writer.callableName.asString() != launcherWriterName ||
                !inJsTargetPackage(writer.packageName.asString())
            ) return@analyze null
        }
        val isJsRunner = jsRunnerOwners.getOrPut(owner) {
            owner.superTypeListEntries.any {
                (it.typeReference?.type as? KaClassType)?.classId?.asSingleFqName()?.asString() == jsTestFramework
            }
        }
        export.takeIf { isJsRunner }
    }
}

fun wasiWhenEntry(selection: KtWhenExpression, jsRunnerOwners: MutableMap<KtClass, Boolean>): KtExpression? {
    val subject = selection.subjectExpression ?: return null
    for (entry in selection.entries) {
        if (entry.guard != null) continue
        val condition = entry.conditions.singleOrNull() as? KtWhenConditionWithExpression ?: continue
        val name = wasiName(condition.expression) ?: continue
        val branch = entry.expression ?: continue
        return verifiedWasiExport(selection, subject, name, branch, jsRunnerOwners)
    }
    return null
}

fun wasiIfEntry(selection: KtIfExpression, jsRunnerOwners: MutableMap<KtClass, Boolean>): KtExpression? {
    val comparison = selection.condition as? KtBinaryExpression ?: return null
    val branch = when (comparison.operationToken) {
        KtTokens.EQEQ -> selection.then
        KtTokens.EXCLEQ -> selection.`else`
        else -> return null
    } ?: return null
    val left = comparison.left ?: return null
    val right = comparison.right ?: return null
    val leftWasi = wasiName(left)
    val rightWasi = wasiName(right)
    return when {
        leftWasi != null && rightWasi == null -> verifiedWasiExport(selection, right, leftWasi, branch, jsRunnerOwners)
        rightWasi != null && leftWasi == null -> verifiedWasiExport(selection, left, rightWasi, branch, jsRunnerOwners)
        else -> null
    }
}

fun KaSession.isCallerSelectedKey(expression: KtExpression?): Boolean {
    return when (expression) {
        is KtNameReferenceExpression -> expression.mainReference.resolveToSymbol() is KaValueParameterSymbol
        is KtDotQualifiedExpression -> {
            val receiver = expression.receiverExpression as? KtNameReferenceExpression ?: return false
            if (receiver.mainReference.resolveToSymbol() !is KaValueParameterSymbol) return false
            val selector = expression.selectorExpression as? KtNameReferenceExpression ?: return false
            val property = selector.mainReference.resolveToSymbol() as? KaPropertySymbol ?: return false
            val constructorParameter = property.psi as? KtParameter ?: return false
            constructorParameter.hasValOrVar()
        }
        else -> false
    }
}

fun selectedLauncherEntries(call: KtCallExpression): List<KtStringTemplateEntry> {
    val argument = call.valueArguments.firstOrNull()?.getArgumentExpression() ?: return emptyList()
    val trimCall = (argument as? KtDotQualifiedExpression)?.selectorExpression as? KtCallExpression
    val template = when {
        argument is KtStringTemplateExpression -> argument
        argument is KtDotQualifiedExpression && trimCall?.calleeExpression?.text == "trimIndent" ->
            argument.receiverExpression as? KtStringTemplateExpression
        else -> null
    } ?: return emptyList()
    val interpolationOffsets = mutableMapOf<Int, KtStringTemplateEntry>()
    val generatedText = buildString {
        for (entry in template.entries) {
            if (entry.expression == null) {
                append(entry.text)
            } else {
                interpolationOffsets[length] = entry
                append(interpolationMarker)
            }
        }
    }
    if (interpolationOffsets.isEmpty()) return emptyList()
    val importedNames = mutableMapOf<String, Int>()
    for (pattern in listOf(namespaceImport, dynamicNamespaceImport)) {
        for (match in pattern.findAll(generatedText)) {
            val name = match.groupValues[1]
            val offset = match.range.first
            importedNames[name] = minOf(importedNames[name] ?: offset, offset)
        }
    }
    if (importedNames.isEmpty()) return emptyList()
    val selected = optionalEntryCall.findAll(generatedText).mapNotNull { match ->
        val importOffset = importedNames[match.groupValues[1]] ?: return@mapNotNull null
        if (importOffset >= match.range.first) return@mapNotNull null
        interpolationOffsets[match.groups[3]?.range?.first]?.takeIf { it.expression?.directName() != null }
    }.toList()
    if (selected.isEmpty()) return emptyList()
    return analyze(call) {
        val writer = call.resolveToCall()?.singleFunctionCallOrNull()?.symbol
        if (writer?.callableId?.asSingleFqName()?.asString() != "kotlin.io.writeText") return@analyze emptyList()
        if (trimCall != null) {
            val trim = trimCall.resolveToCall()?.singleFunctionCallOrNull()?.symbol
            if (trim?.callableId?.asSingleFqName()?.asString() != "kotlin.text.trimIndent") return@analyze emptyList()
        }
        selected.filter { isCallerSelectedKey(it.expression) }
    }
}

val exportInspection = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    if (!inJsTargetPackage(file.packageFqName.asString())) return@localInspection

    val jsRunnerOwners = mutableMapOf<KtClass, Boolean>()
    for (selection in file.descendantsOfType<KtWhenExpression>()) {
        val export = wasiWhenEntry(selection, jsRunnerOwners) ?: continue
        inspection.registerProblem(export, "This JavaScript test runner selects the WASI unit-test export")
    }
    for (selection in file.descendantsOfType<KtIfExpression>()) {
        val export = wasiIfEntry(selection, jsRunnerOwners) ?: continue
        inspection.registerProblem(export, "This JavaScript test runner selects the WASI unit-test export")
    }
    for (call in file.descendantsOfType<KtCallExpression>()) {
        if (call.calleeExpression?.text != "writeText") continue
        for (entry in selectedLauncherEntries(call)) {
            inspection.registerProblem(entry, "This generated JavaScript launcher optionally calls a caller-selected export")
        }
    }
}

listOf(
    InspectionKts(
        id = "wasm-js-test-runner-allows-wasi-export",
        localTool = exportInspection,
        language = "kotlin",
        name = "Variable entry exports in JavaScript launchers",
        htmlDescription = """
            <html><body>
            The Wasm/JS test launcher should use the fixed JavaScript unit-test entry point rather than select the WASI export.
            This inspection reports a WASI export selected from the Wasm target type in the JavaScript test framework
            and optional calls to caller-selected namespace exports in generated JavaScript modules in the Gradle JS target.
            An optional call can do nothing when the requested export is absent.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
