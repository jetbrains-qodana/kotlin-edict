import com.intellij.openapi.progress.ProgressManager
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.KaImplicitInvokeCall
import org.jetbrains.kotlin.analysis.api.resolution.successfulFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtCallableReferenceExpression
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtSimpleNameExpression

fun isPrivateHelper(function: KtNamedFunction): Boolean =
    function.nameIdentifier != null && function.hasBody() &&
        (function.parent is KtFile || function.parent is KtClassBody) &&
        function.hasModifier(KtTokens.PRIVATE_KEYWORD)

fun useName(expression: KtExpression): KtSimpleNameExpression? = when (expression) {
    is KtCallExpression -> expression.calleeExpression as? KtNameReferenceExpression
    is KtBinaryExpression -> expression.operationReference.takeIf { it.getReferencedNameElementType() == KtTokens.IDENTIFIER }
    is KtNameReferenceExpression -> {
        val callableReference = expression.parent as? KtCallableReferenceExpression
        expression.takeIf { callableReference != null && it.textOffset > callableReference.doubleColonTokenReference.textOffset }
    }
    else -> null
}

val callerBeforeHelper = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val helpers = file.descendantsOfType<KtNamedFunction>().filter(::isPrivateHelper)
        .associateWith { it.textRange }
    if (helpers.isEmpty()) return@localInspection

    val helperNames = helpers.keys.mapNotNullTo(hashSetOf()) { it.name }
    val aliases = file.importDirectives.mapNotNull { directive ->
        val alias = directive.aliasName ?: return@mapNotNull null
        val importedName = directive.importedFqName?.shortName()?.asString() ?: return@mapNotNull null
        if (importedName in helperNames) alias to importedName else null
    }
    val possibleNames = helperNames + aliases.map { it.first }
    val firstUse = mutableMapOf<KtNamedFunction, Int>()
    val firstUnresolved = mutableMapOf<String, Int>()

    analyze(file) {
        for (expression in file.descendantsOfType<KtExpression>()) {
            ProgressManager.checkCanceled()
            val reference = useName(expression) ?: continue
            val name = reference.getReferencedName()
            if (name !in possibleNames) continue
            val offset = reference.textOffset

            val symbol = if (expression is KtNameReferenceExpression) {
                expression.mainReference.resolveToSymbol()
            } else {
                val call = expression.resolveToCall()?.successfulFunctionCallOrNull()
                if (call is KaImplicitInvokeCall) continue
                call?.symbol
            }
            if (symbol == null) {
                firstUnresolved.merge(name, offset, ::minOf)
                continue
            }

            val helper = symbol.psi as? KtNamedFunction ?: continue
            val declarationRange = helpers[helper] ?: continue
            if (!declarationRange.containsOffset(offset)) firstUse.merge(helper, offset, ::minOf)
        }
    }

    val potentialEarlierUse = firstUnresolved.toMutableMap()
    for ((alias, importedName) in aliases) {
        val offset = firstUnresolved[alias] ?: continue
        potentialEarlierUse.merge(importedName, offset, ::minOf)
    }

    for ((helper, useOffset) in firstUse) {
        val identifier = helper.nameIdentifier ?: continue
        val earlierUnresolved = potentialEarlierUse[helper.name]
        if (useOffset <= helpers.getValue(helper).endOffset ||
            earlierUnresolved != null && earlierUnresolved < useOffset ||
            !helper.parent.textRange.containsOffset(useOffset)
        ) continue
        inspection.registerProblem(identifier, "Private function is declared before its first named call or callable reference")
    }
}

listOf(
    InspectionKts(
        id = "private-helper-before-first-caller",
        language = "kotlin",
        name = "Private function before its first use",
        htmlDescription = """
            <p>Reports a private Kotlin function declared above its first named call or callable reference
            in the file, when that use is within the file or class body containing the declaration.</p>
            <p>Named calls include explicit calls to operator functions and identifier infix calls.
            Implicit operator syntax and references within the function's own declaration are ignored.
            Placing the helper after the code that first uses it supports top-down reading.</p>
        """.trimIndent(),
        localTool = callerBeforeHelper,
        level = HighlightDisplayLevel.WEAK_WARNING,
    )
)
