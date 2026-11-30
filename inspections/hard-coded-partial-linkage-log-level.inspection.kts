import com.intellij.openapi.progress.ProgressManager
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.successfulConstructorCallOrNull
import org.jetbrains.kotlin.analysis.api.symbols.KaEnumEntrySymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtPsiUtil
import org.jetbrains.kotlin.psi.KtWhenConditionWithExpression
import org.jetbrains.kotlin.psi.KtWhenEntry
import org.jetbrains.kotlin.psi.KtWhenExpression

fun KtExpression.entryReference(): KtNameReferenceExpression? = when (val expression = KtPsiUtil.deparenthesize(this)) {
    is KtNameReferenceExpression -> expression
    is KtDotQualifiedExpression -> expression.selectorExpression as? KtNameReferenceExpression
    else -> null
}

fun KtCallExpression.directWhenBranch(): KtWhenEntry? {
    val qualified = (parent as? KtDotQualifiedExpression)?.takeIf { it.selectorExpression == this }
    var result: KtExpression = qualified ?: this
    while (true) {
        val wrapper = result.parent as? KtParenthesizedExpression ?: break
        result = wrapper
    }
    return (result.parent as? KtWhenEntry)?.takeIf { it.expression == result }
}

fun KaSession.explicitSilentMapping(call: KtCallExpression, silentNames: Set<String>): Boolean? {
    val branch = call.directWhenBranch() ?: return false
    val whenExpression = branch.parent as? KtWhenExpression ?: return false
    val condition = (branch.conditions.singleOrNull() as? KtWhenConditionWithExpression)?.expression ?: return false
    if (whenExpression.subjectExpression != null || whenExpression.subjectVariable != null) {
        val reference = condition.entryReference()?.takeIf { it.getReferencedName() in silentNames } ?: return false
        val mode = reference.mainReference.resolveToSymbol() ?: return null
        return mode is KaEnumEntrySymbol && mode.name.asString() == "SILENT"
    }

    val equality = KtPsiUtil.deparenthesize(condition) as? KtBinaryExpression ?: return false
    if (equality.operationToken != KtTokens.EQEQ && equality.operationToken != KtTokens.EQEQEQ) return false
    val left = equality.left ?: return null
    val right = equality.right ?: return null
    for ((candidate, other) in listOf(left to right, right to left)) {
        val reference = candidate.entryReference()?.takeIf { it.getReferencedName() in silentNames } ?: continue
        val symbol = reference.mainReference.resolveToSymbol() ?: return null
        if (symbol !is KaEnumEntrySymbol || symbol.name.asString() != "SILENT") continue
        val enumClassId = symbol.callableId?.classId ?: return null
        val otherType = other.expressionType as? KaClassType ?: return null
        if (otherType.classId != enumClassId) continue
        val otherReference = other.entryReference()
        if (otherReference != null) {
            val otherSymbol = otherReference.mainReference.resolveToSymbol() ?: return null
            if (otherSymbol is KaEnumEntrySymbol) continue
        }
        return true
    }
    return false
}

val partialLinkageLogLevel = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val silentNames = file.importDirectives.mapNotNullTo(mutableSetOf("SILENT")) { directive ->
        directive.aliasName?.takeIf { directive.importedFqName?.shortName()?.asString() == "SILENT" }
    }
    for (call in file.descendantsOfType<KtCallExpression>()) {
        ProgressManager.checkCanceled()
        if (call.valueArguments.none { it.getArgumentExpression()?.entryReference()?.getReferencedName() in silentNames }) continue
        val problem = analyze(call) {
            val resolvedCall = call.resolveToCall()?.successfulConstructorCallOrNull() ?: return@analyze null
            val constructor = resolvedCall.signature.symbol
            if (constructor.containingClassId?.shortClassName?.asString() != "PartialLinkageConfig") return@analyze null

            val logLevel = resolvedCall.valueArgumentMapping.entries.singleOrNull { it.value.symbol.name.asString() == "logLevel" }
                ?: return@analyze null
            val levelType = (logLevel.value.returnType as? KaClassType)?.classId ?: return@analyze null
            if (levelType.shortClassName.asString() != "PartialLinkageLogLevel") return@analyze null
            val reference = logLevel.key.entryReference()?.takeIf { it.getReferencedName() in silentNames } ?: return@analyze null
            val level = reference.mainReference.resolveToSymbol() as? KaEnumEntrySymbol ?: return@analyze null
            if (level.name.asString() != "SILENT" || level.callableId?.classId != levelType) return@analyze null

            if (explicitSilentMapping(call, silentNames) != false) return@analyze null
            reference
        } ?: continue
        inspection.registerProblem(problem, "Use DEFAULT if this partial-linkage configuration should follow the production log level")
    }
}

listOf(
    InspectionKts(
        id = "hard-coded-partial-linkage-log-level",
        language = "kotlin",
        localTool = partialLinkageLogLevel,
        name = "Hard-coded SILENT partial-linkage log level",
        htmlDescription = """
            <html><body>
            Reports a direct <code>SILENT</code> enum entry passed as the log level to a
            <code>PartialLinkageConfig</code> constructor, except when directly mapping an
            enum's <code>SILENT</code> case in a <code>when</code> branch. This includes
            a subjectless branch that directly compares a value of the same enum to its
            <code>SILENT</code> entry for equality.
            Use <code>PartialLinkageLogLevel.DEFAULT</code> when the configuration should follow
            the production default rather than pinning the log level to <code>SILENT</code>.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    )
)
