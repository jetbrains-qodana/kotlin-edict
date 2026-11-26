import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.*

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
    Reports Boolean constructor properties whose default is <code>true</code>, whose constructor calls
    in the current file never supply <code>false</code>, and which are compared with another Boolean
    expression. Such an option does not select an alternative behavior in this file; the compared
    Boolean expression can be used directly.
    </body>
    </html>
""".trimIndent()

val alwaysTrueFilteringOptionInspection = localInspection { psiFile, inspection ->
    val kotlinFile = psiFile as? KtFile ?: return@localInspection
    val calls = kotlinFile.descendantsOfType<KtCallExpression>().toList()
    val references = kotlinFile.descendantsOfType<KtNameReferenceExpression>().toList()

    fun KtCallExpression.resolvedClass(): KtClass? {
        val resolved = (calleeExpression as? KtNameReferenceExpression)?.reference?.resolve()
        return when (resolved) {
            is KtClass -> resolved
            is KtPrimaryConstructor -> resolved.parent as? KtClass
            else -> null
        }
    }

    fun isBoolean(expression: KtExpression): Boolean = analyze(expression) {
        expression.expressionType?.expandedSymbol?.getFQN() == "kotlin.Boolean"
    }

    val constructorParametersByClass = kotlinFile.descendantsOfType<KtClass>().associateWith { klass ->
        val parameters = klass.primaryConstructorParameters
        parameters to parameters.mapNotNull { parameter ->
            parameter.name?.let { it to parameter }
        }.toMap()
    }

    val candidateParameters = constructorParametersByClass.values
        .asSequence()
        .flatMap { it.first.asSequence() }
        .filter { parameter ->
            parameter.valOrVarKeyword != null &&
                parameter.defaultValue?.text == "true" &&
                analyze(parameter) {
                    parameter.returnType.expandedSymbol?.getFQN() == "kotlin.Boolean"
                }
        }
        .toSet()
    if (candidateParameters.isEmpty()) return@localInspection

    val classesWithCalls = mutableSetOf<KtClass>()
    val parametersGivenNonTrueArguments = mutableSetOf<KtParameter>()
    calls.forEach { call ->
        val targetClass = call.resolvedClass() ?: return@forEach
        classesWithCalls += targetClass
        val (parameters, parametersByName) = constructorParametersByClass[targetClass] ?: return@forEach
        var positionalIndex = 0
        call.valueArguments.forEach { argument ->
            val argumentName = argument.getArgumentName()?.text
            val parameter = if (argumentName != null) {
                parametersByName[argumentName]
            } else {
                parameters.getOrNull(positionalIndex++)
            }
            if (parameter in candidateParameters && argument.getArgumentExpression()?.text != "true") {
                parametersGivenNonTrueArguments += parameter!!
            }
        }
    }

    val parametersComparedWithBoolean = references.mapNotNullTo(mutableSetOf()) { reference ->
        val comparison = reference.parent as? KtBinaryExpression ?: return@mapNotNullTo null
        if (comparison.operationToken != KtTokens.EQEQ && comparison.operationToken != KtTokens.EXCLEQ) {
            return@mapNotNullTo null
        }
        val other = when (reference) {
            comparison.left -> comparison.right
            comparison.right -> comparison.left
            else -> null
        } ?: return@mapNotNullTo null
        val parameter = reference.reference?.resolve() as? KtParameter ?: return@mapNotNullTo null
        if (parameter !in candidateParameters) return@mapNotNullTo null
        parameter.takeIf { isBoolean(other) }
    }

    candidateParameters.forEach { parameter ->
        val containingClass = parameter.parent?.parent?.parent as? KtClass ?: return@forEach
        if (containingClass !in classesWithCalls) return@forEach
        if (parameter in parametersGivenNonTrueArguments) return@forEach
        if (parameter !in parametersComparedWithBoolean) return@forEach

        inspection.registerProblem(
            parameter.nameIdentifier ?: parameter,
            "This Boolean option is only constructed as true in this file and is redundant in Boolean comparisons"
        )
    }
}

listOf(
    InspectionKts(
        id = "always-true-filtering-option",
        localTool = alwaysTrueFilteringOptionInspection,
        name = "Always-true Boolean filtering option",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
