import com.intellij.openapi.progress.ProgressManager
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.components.resolveToCall
import org.jetbrains.kotlin.analysis.api.resolution.successfulFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaFunctionSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbolModality
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.psi.*

val supportWording = Regex("\\b(?:is|are|was|were|be|been|being)\\s+supported\\s+only\\s+for\\b", RegexOption.IGNORE_CASE)

fun messageLiterals(
    root: KtExpression,
    isStringPlus: (KtBinaryExpression) -> Boolean,
): List<KtLiteralStringTemplateEntry> {
    val matches = mutableListOf<KtLiteralStringTemplateEntry>()
    val text = StringBuilder()
    val entries = mutableListOf<Pair<Int, KtLiteralStringTemplateEntry>>()

    fun finishRun() {
        var entryIndex = 0
        for (match in supportWording.findAll(text)) {
            ProgressManager.checkCanceled()
            while (entryIndex + 1 < entries.size && entries[entryIndex + 1].first <= match.range.first) {
                entryIndex++
            }
            val entry = entries[entryIndex].second
            if (matches.lastOrNull() != entry) matches += entry
        }
        text.clear()
        entries.clear()
    }

    val pending = ArrayDeque<KtExpression?>()
    fun pushBranch(result: KtExpression?) {
        if (result == null) return
        pending.addLast(null)
        pending.addLast(result)
    }

    pending.addLast(root)
    while (pending.isNotEmpty()) {
        ProgressManager.checkCanceled()
        when (val expression = pending.removeLast()) {
            is KtStringTemplateExpression -> for (entry in expression.entries) {
                ProgressManager.checkCanceled()
                if (entry is KtLiteralStringTemplateEntry) {
                    val literal = entry.text
                    if (literal.isNotEmpty()) {
                        entries += text.length to entry
                        text.append(literal)
                    }
                } else {
                    finishRun()
                }
            }
            is KtParenthesizedExpression -> pending.addLast(expression.expression)
            is KtBlockExpression -> pending.addLast(expression.statements.lastOrNull())
            is KtIfExpression -> {
                finishRun()
                pushBranch(expression.`else`)
                pushBranch(expression.then)
            }
            is KtWhenExpression -> {
                finishRun()
                for (entry in expression.entries.asReversed()) {
                    ProgressManager.checkCanceled()
                    pushBranch(entry.expression)
                }
            }
            is KtBinaryExpression -> if (expression.operationToken == KtTokens.PLUS && isStringPlus(expression)) {
                pending.addLast(expression.right)
                pending.addLast(expression.left)
            } else {
                finishRun()
            }
            else -> finishRun()
        }
    }
    finishRun()
    return matches
}

fun diagnosticMessageParameter(symbol: KaFunctionSymbol): Name? {
    return when (symbol.callableId?.asSingleFqName()?.asString()) {
        "org.jetbrains.kotlin.diagnostics.KtDiagnosticFactoryToRendererMap.put",
        "org.jetbrains.kotlin.backend.konan.reportCompilationError",
        "org.jetbrains.kotlin.cli.common.messages.MessageCollector.report" ->
            symbol.valueParameters.firstOrNull { it.name.asString() == "message" }?.name
        else -> null
    }
}

fun KaSession.forwardedMessageParameter(function: KtNamedFunction): Name? {
    val expression = if (function.hasBlockBody()) {
        val statement = (function.bodyExpression as? KtBlockExpression)?.statements?.singleOrNull() ?: return null
        if (statement is KtReturnExpression) statement.returnedExpression else statement
    } else {
        function.bodyExpression
    }
    val body = KtPsiUtil.deparenthesize(expression) ?: return null
    val call = when (body) {
        is KtCallExpression -> body
        is KtQualifiedExpression -> body.selectorExpression as? KtCallExpression
        else -> null
    } ?: return null
    val resolved = call.resolveToCall()?.successfulFunctionCallOrNull() ?: return null
    val parameter = diagnosticMessageParameter(resolved.symbol) ?: return null
    val argument = resolved.valueArgumentMapping.entries.singleOrNull { it.value.symbol.name == parameter }?.key ?: return null
    val reference = KtPsiUtil.deparenthesize(argument) as? KtNameReferenceExpression ?: return null
    val declaration = reference.mainReference.resolve() as? KtParameter ?: return null
    return declaration.nameAsName?.takeIf { declaration.parent == function.valueParameterList }
}

val diagnosticOnlyPlacement = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val wrappers = mutableMapOf<KtNamedFunction, Name?>()
    for (call in file.descendantsOfType<KtCallExpression>()) {
        ProgressManager.checkCanceled()
        val candidates = call.valueArguments.mapNotNull { argument ->
            argument.getArgumentExpression()?.takeIf { messageLiterals(it) { true }.isNotEmpty() }
        }
        if (candidates.isEmpty()) continue
        val matches = analyze(call) {
            val resolved = call.resolveToCall()?.successfulFunctionCallOrNull() ?: return@analyze emptyList()
            val symbol = resolved.symbol
            val parameter = diagnosticMessageParameter(symbol) ?: run {
                if (symbol.modality != KaSymbolModality.FINAL) return@analyze emptyList()
                val function = symbol.psi as? KtNamedFunction ?: return@analyze emptyList()
                if (function.containingFile != file) return@analyze emptyList()
                if (!wrappers.containsKey(function)) wrappers[function] = forwardedMessageParameter(function)
                wrappers[function] ?: return@analyze emptyList()
            }
            candidates.filter { candidate ->
                val argument = resolved.valueArgumentMapping[candidate]
                    ?: resolved.valueArgumentMapping[KtPsiUtil.deparenthesize(candidate)]
                argument?.symbol?.name == parameter
            }
                .flatMap { candidate ->
                    messageLiterals(candidate) { plus ->
                        val target = plus.resolveToCall()?.successfulFunctionCallOrNull()?.symbol
                        target?.callableId?.asSingleFqName()?.asString() == "kotlin.String.plus"
                    }
                }
        }
        for (literal in matches) {
            inspection.registerProblem(literal, "Place 'only' before 'supported' in this compiler diagnostic.")
        }
    }
}

listOf(
    InspectionKts(
        id = "compiler-diagnostic-supported-only-for-wording",
        language = "kotlin",
        localTool = diagnosticOnlyPlacement,
        name = "Placement of 'only' in compiler diagnostic wording",
        htmlDescription = """
            <html><body>
            Reports forms such as <code>is supported only for</code> in literal message text, including adjacent
            string literals, passed to recognized compiler diagnostic APIs or their direct same-file wrappers.
            For consistent wording, use <code>is only supported for</code>.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    )
)
