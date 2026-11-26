import org.intellij.lang.annotations.Language
import com.intellij.psi.PsiElement
import org.jetbrains.kotlin.psi.KtArrayAccessExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtCallableDeclaration
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtConstructor
import org.jetbrains.kotlin.psi.KtFunctionLiteral
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtNullableType
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtReturnExpression
import org.jetbrains.kotlin.psi.KtUserType
import org.jetbrains.kotlin.psi.psiUtil.getStrictParentOfType

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
    Reports simple-name lookup functions that query only their immediate class context even though
    that context exposes a lexical enclosing-class link. Lexical lookup should continue through
    enclosing classes when the immediate class does not contain the requested member.
    </body>
    </html>
""".trimIndent()

fun KtUserType.referencedClass(): KtClass? {
    val reference = referenceExpression as? KtNameReferenceExpression ?: return null
    return when (val resolved = reference.reference?.resolve()) {
        is KtClass -> resolved
        is KtConstructor<*> -> resolved.getStrictParentOfType<KtClass>()
        else -> null
    }
}

fun KtCallableDeclaration.referencedClass(): KtClass? {
    var typeElement = typeReference?.typeElement ?: return null
    while (typeElement is KtNullableType) {
        typeElement = typeElement.innerType ?: return null
    }
    val userType = typeElement as? KtUserType ?: return null
    return userType.referencedClass()
}

fun KtClass.contextTypeFamily(
    directSupertypesByClass: MutableMap<KtClass, Set<KtClass>>,
): Set<KtClass> {
    val family = linkedSetOf<KtClass>()
    val pending = mutableListOf(this)
    var nextIndex = 0
    while (nextIndex < pending.size && family.size < 64) {
        val current = pending[nextIndex++]
        if (!family.add(current)) continue
        val directSupertypes = directSupertypesByClass.getOrPut(current) {
            current.superTypeListEntries.mapNotNullTo(linkedSetOf()) { superType ->
                val userType = superType.descendantsOfType<KtUserType>().firstOrNull()
                    ?: return@mapNotNullTo null
                userType.referencedClass()
            }
        }
        directSupertypes.forEach { supertype ->
            if (supertype !in family) pending += supertype
        }
    }
    return family
}

fun KtCallableDeclaration.hasLexicalEnclosingClassName(): Boolean {
    val normalizedName = name?.lowercase() ?: return false
    val namesTypeContainer = "class" in normalizedName || "type" in normalizedName
    val namesLexicalContainer = "outer" in normalizedName ||
        "enclosing" in normalizedName ||
        "containing" in normalizedName
    return namesTypeContainer && namesLexicalContainer
}

fun KtClass.enclosingClassLinks(
    directSupertypesByClass: MutableMap<KtClass, Set<KtClass>>,
): Set<KtCallableDeclaration> {
    val contextTypes = contextTypeFamily(directSupertypesByClass)
    return contextTypes.flatMapTo(linkedSetOf()) { contextType ->
        val constructorProperties = contextType.primaryConstructorParameters
            .filter(KtParameter::hasValOrVar)
        val bodyProperties = contextType.declarations.filterIsInstance<KtProperty>()
        (constructorProperties + bodyProperties).filter { member ->
            member.hasLexicalEnclosingClassName() && member.referencedClass() in contextTypes
        }
    }
}

data class FunctionReferenceSummary(
    val resolvedDeclarations: Set<PsiElement>,
    val returnedDeclarations: Set<PsiElement>,
)

val immediateClassOnlyLookup = localInspection { psiFile, inspection ->
    val referencesByFunction = mutableMapOf<KtNamedFunction, MutableList<KtNameReferenceExpression>>()
    val functionParametersByFunction = mutableMapOf<KtNamedFunction, Set<KtParameter>>()
    val useFlagsByLambdaOperation =
        mutableMapOf<KtLambdaExpression, MutableMap<PsiElement, Int>>()
    psiFile.descendantsOfType<KtNameReferenceExpression>().forEach { reference ->
        val function = reference.getStrictParentOfType<KtNamedFunction>() ?: return@forEach
        referencesByFunction.getOrPut(function, ::mutableListOf) += reference

        val functionLiteral = reference.getStrictParentOfType<KtFunctionLiteral>()
            ?: return@forEach
        val lambda = functionLiteral.parent as? KtLambdaExpression ?: return@forEach
        val resolved = reference.reference?.resolve() ?: return@forEach
        val functionParameters = functionParametersByFunction.getOrPut(function) {
            function.valueParameters.toSet()
        }
        val useFlag = when {
            resolved in functionParameters -> 1
            resolved is KtParameter &&
                resolved.getStrictParentOfType<KtFunctionLiteral>() == functionLiteral -> 2
            reference.getReferencedName() == "it" -> 2
            else -> return@forEach
        }

        var ancestor = reference.parent
        while (ancestor != null && ancestor != lambda &&
            ancestor !is KtCallExpression && ancestor !is KtArrayAccessExpression
        ) {
            ancestor = ancestor.parent
        }
        if (ancestor is KtCallExpression || ancestor is KtArrayAccessExpression) {
            val flagsByOperation = useFlagsByLambdaOperation.getOrPut(lambda, ::mutableMapOf)
            flagsByOperation[ancestor] = flagsByOperation.getOrDefault(ancestor, 0) or useFlag
        }
    }
    val lookupUseByLambda = useFlagsByLambdaOperation.mapValues { (_, flagsByOperation) ->
        flagsByOperation.values.any { it == 3 }
    }
    val enclosingLinksByClass = mutableMapOf<KtClass, Set<KtCallableDeclaration>>()
    val directSupertypesByClass = mutableMapOf<KtClass, Set<KtClass>>()
    val referenceSummariesByFunction = mutableMapOf<KtNamedFunction, FunctionReferenceSummary>()

    psiFile.descendantsOfType<KtQualifiedExpression>().forEach { qualifiedLookup ->
        val function = qualifiedLookup.getStrictParentOfType<KtNamedFunction>() ?: return@forEach
        val selector = qualifiedLookup.selectorExpression as? KtCallExpression ?: return@forEach
        val selectorReference = selector.calleeExpression as? KtNameReferenceExpression ?: return@forEach
        if (selectorReference.getReferencedName() != "let") return@forEach

        val localResult = qualifiedLookup.parent as? KtProperty
        val isLocalResultInitializer = localResult?.initializer == qualifiedLookup
        val isExpressionBody = function.bodyExpression == qualifiedLookup
        val isDirectReturn = qualifiedLookup.parent is KtReturnExpression
        if (!isLocalResultInitializer && !isExpressionBody && !isDirectReturn) return@forEach

        val rootReference = qualifiedLookup.receiverExpression as? KtNameReferenceExpression ?: return@forEach
        if (selectorReference.reference?.resolve() == null) return@forEach
        val lambda = selector.descendantsOfType<KtLambdaExpression>().firstOrNull() ?: return@forEach
        if (lookupUseByLambda[lambda] != true) return@forEach
        val rootDeclaration = rootReference.reference?.resolve() as? KtCallableDeclaration ?: return@forEach
        val rootClass = rootDeclaration.referencedClass() ?: return@forEach
        val enclosingLinks = enclosingLinksByClass.getOrPut(rootClass) {
            rootClass.enclosingClassLinks(directSupertypesByClass)
        }
        if (enclosingLinks.isEmpty()) return@forEach

        val referenceSummary = referenceSummariesByFunction.getOrPut(function) {
            val resolvedDeclarations = linkedSetOf<PsiElement>()
            val returnedDeclarations = linkedSetOf<PsiElement>()
            referencesByFunction[function].orEmpty().forEach { reference ->
                val declaration = reference.reference?.resolve() ?: return@forEach
                resolvedDeclarations += declaration
                if (reference.getStrictParentOfType<KtReturnExpression>() != null) {
                    returnedDeclarations += declaration
                }
            }
            FunctionReferenceSummary(resolvedDeclarations, returnedDeclarations)
        }
        if (isLocalResultInitializer) {
            if (localResult !in referenceSummary.returnedDeclarations) return@forEach
        }

        val enclosingLinkIsUsed = enclosingLinks.any { it in referenceSummary.resolvedDeclarations }
        if (enclosingLinkIsUsed) return@forEach

        val problemElement = when {
            isLocalResultInitializer -> localResult
            isExpressionBody -> function
            else -> qualifiedLookup
        } ?: return@forEach
        inspection.registerProblem(
            problemElement,
            "This simple-name lookup checks only the immediate class; continue through lexical enclosing classes when the member is absent",
        )
    }
}

listOf(
    InspectionKts(
        id = "bare-name-lookup-ignores-outer-classes",
        localTool = immediateClassOnlyLookup,
        name = "Simple-name lookup stops at the immediate class",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
