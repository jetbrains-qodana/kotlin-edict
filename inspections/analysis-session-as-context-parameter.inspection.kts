import com.intellij.openapi.progress.ProgressManager
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaErrorType
import org.jetbrains.kotlin.analysis.api.types.fullyExpandedType
import org.jetbrains.kotlin.analysis.api.types.isMarkedNullable
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtTypeAlias
import org.jetbrains.kotlin.psi.KtTypeReference
import org.jetbrains.kotlin.psi.KtUserType

val sessionTypeNames = setOf(
    "org.jetbrains.kotlin.analysis.api.KaSession",
    "org.jetbrains.kotlin.analysis.api.fir.KaFirSession",
)

val analysisSessionSignatureInspection = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val possibleTypeNames = sessionTypeNames.mapTo(mutableSetOf()) { it.substringAfterLast('.') }
    for (directive in file.importDirectives) {
        val alias = directive.aliasName ?: continue
        if (directive.importedFqName?.asString() in sessionTypeNames) possibleTypeNames.add(alias)
    }
    for (alias in file.descendantsOfType<KtTypeAlias>()) {
        ProgressManager.checkCanceled()
        alias.name?.let(possibleTypeNames::add)
    }

    fun couldBeSession(type: KtTypeReference): Boolean {
        val userType = type.typeElement as? KtUserType ?: return false
        return userType.referencedName in possibleTypeNames
    }

    for (function in file.descendantsOfType<KtNamedFunction>()) {
        ProgressManager.checkCanceled()
        if (function.nameIdentifier == null || function.hasModifier(KtTokens.OVERRIDE_KEYWORD) ||
            function.hasModifier(KtTokens.EXPECT_KEYWORD) || function.hasModifier(KtTokens.ACTUAL_KEYWORD) ||
            function.hasModifier(KtTokens.EXTERNAL_KEYWORD)
        ) continue

        val receiverType = function.receiverTypeReference?.takeIf(::couldBeSession)
        val parameters = function.valueParameters.filter { it.typeReference?.let(::couldBeSession) == true }
        if (receiverType == null && parameters.isEmpty()) continue

        val owner = (function.parent as? KtClassBody)?.parent as? KtClass
        val fixedParameterList = function.hasModifier(KtTokens.OPERATOR_KEYWORD) ||
            function.hasModifier(KtTokens.INFIX_KEYWORD) || function.hasModifier(KtTokens.OPEN_KEYWORD) ||
            function.hasModifier(KtTokens.ABSTRACT_KEYWORD) ||
            (owner?.isInterface() == true && !function.hasModifier(KtTokens.PRIVATE_KEYWORD))
        val eligibleParameters = if (fixedParameterList) emptyList() else parameters.filterNot {
            it.isVarArg || it.hasDefaultValue()
        }
        if (receiverType == null && eligibleParameters.isEmpty()) continue

        val contextTypes = function.contextParameters.mapNotNull { it.typeReference } +
            function.contextReceivers.mapNotNull { it.typeReference() }
        val problemType = analyze(function) {
            fun isSession(reference: KtTypeReference): Boolean? = when (val type = reference.type.fullyExpandedType) {
                is KaErrorType -> null
                is KaClassType -> !type.isMarkedNullable && type.classId.asSingleFqName().asString() in sessionTypeNames
                else -> false
            }

            val matchingReceiver = receiverType?.takeIf { isSession(it) ?: return@analyze null }
            val matchingParameters = parameters.filter { parameter ->
                val reference = parameter.typeReference ?: return@analyze null
                isSession(reference) ?: return@analyze null
            }
            if (contextTypes.any { couldBeSession(it) && (isSession(it) ?: return@analyze null) }) return@analyze null

            if (matchingReceiver != null && matchingParameters.isEmpty()) return@analyze matchingReceiver
            if (matchingReceiver != null || matchingParameters.size != 1) return@analyze null

            matchingParameters.single().takeIf { it in eligibleParameters }?.typeReference
        }
        if (problemType != null) {
            inspection.registerProblem(problemType, "Consider declaring the analysis session as a context parameter")
        }
    }
}

listOf(
    InspectionKts(
        id = "analysis-session-as-context-parameter",
        language = "kotlin",
        localTool = analysisSessionSignatureInspection,
        name = "Analysis session declared as an ordinary parameter or extension receiver",
        htmlDescription = """
            <html><body>
            Reports Kotlin functions that declare a non-null Analysis API session as an extension receiver or
            as a required ordinary parameter on a non-virtual function. Recognizes direct references and
            same-file type aliases. Ignores overriding declarations and signatures with multiple recognized
            sessions. For a helper using the caller's active session, a context parameter
            lets the caller invoke the helper directly in its analysis context.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
