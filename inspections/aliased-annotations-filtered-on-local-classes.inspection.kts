import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtBinaryExpressionWithTypeRHS
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtQualifiedExpression

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
        Reports annotation-processing filters that unconditionally discard types with an abbreviated type.
        Such filters also discard aliased annotations on local classes, even though local-class predicate
        matching uses resolved annotations and must retain them. Guard the filter so local classes keep aliases.
    </body>
    </html>
""".trimIndent()

fun KtExpression.isNullLiteral(): Boolean =
    this is KtConstantExpression && text == "null"

fun KtExpression.abbreviatedTypeReference(): KtNameReferenceExpression? {
    val qualified = this as? KtQualifiedExpression ?: return null
    val selector = qualified.selectorExpression as? KtNameReferenceExpression ?: return null
    return selector.takeIf { it.getReferencedName() == "abbreviatedType" }
}

fun KtExpression.accessChainContainsReference(name: String): Boolean = when (this) {
    is KtNameReferenceExpression -> getReferencedName() == name
    is KtQualifiedExpression ->
        receiverExpression.accessChainContainsReference(name) ||
            (selectorExpression as? KtExpression)?.accessChainContainsReference(name) == true
    is KtBinaryExpressionWithTypeRHS -> left?.accessChainContainsReference(name) == true
    is KtParenthesizedExpression -> expression?.accessChainContainsReference(name) == true
    else -> false
}

fun KtCallExpression.mapsAnnotationTypeReference(): Boolean {
    val callee = calleeExpression as? KtNameReferenceExpression ?: return false
    if (callee.getReferencedName() !in setOf("map", "mapNotNull")) return false
    val lambda = lambdaArguments.singleOrNull()?.getLambdaExpression() ?: return false
    val mapping = lambda.bodyExpression?.statements?.singleOrNull() ?: return false
    return mapping.accessChainContainsReference("annotationTypeRef")
}

fun KtExpression.refersToFilterElement(lambda: KtLambdaExpression): Boolean {
    val explicitParameters = lambda.valueParameters
    val parameterName = when (explicitParameters.size) {
        0 -> "it"
        1 -> explicitParameters.single().name ?: return false
        else -> return false
    }
    return accessChainContainsReference(parameterName)
}

val aliasedAnnotationsFilteredOnLocalClasses = localInspection { psiFile, inspection ->
    val kotlinFile = psiFile as? KtFile ?: return@localInspection

    kotlinFile.descendantsOfType<KtCallExpression>().forEach { call ->
        val callee = call.calleeExpression as? KtNameReferenceExpression ?: return@forEach
        if (callee.getReferencedName() != "filter") return@forEach

        val lambda = call.lambdaArguments.singleOrNull()?.getLambdaExpression() ?: return@forEach
        val predicate = lambda.bodyExpression?.statements?.singleOrNull() as? KtBinaryExpression ?: return@forEach
        if (predicate.operationToken != KtTokens.EQEQ) return@forEach

        val abbreviatedType = when {
            predicate.left?.isNullLiteral() == true -> predicate.right?.abbreviatedTypeReference()
            predicate.right?.isNullLiteral() == true -> predicate.left?.abbreviatedTypeReference()
            else -> null
        } ?: return@forEach

        val abbreviationAccess = abbreviatedType.parent as? KtQualifiedExpression ?: return@forEach
        val abbreviatedReceiver = abbreviationAccess.receiverExpression
        if (!abbreviatedReceiver.refersToFilterElement(lambda)) return@forEach

        val receiver = (call.parent as? KtDotQualifiedExpression)?.receiverExpression
        val precedingMapper = (receiver as? KtDotQualifiedExpression)?.selectorExpression as? KtCallExpression
        val processesAnnotationTypes = abbreviatedReceiver.accessChainContainsReference("annotationTypeRef") ||
            precedingMapper?.mapsAnnotationTypeReference() == true
        if (!processesAnnotationTypes) return@forEach

        inspection.registerProblem(
            abbreviatedType,
            "This annotation filter unconditionally discards aliased annotations; retain them for local classes",
        )
    }
}

listOf(
    InspectionKts(
        id = "aliased-annotations-filtered-on-local-classes",
        localTool = aliasedAnnotationsFilteredOnLocalClasses,
        name = "Aliased annotations filtered on local classes",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    ),
)