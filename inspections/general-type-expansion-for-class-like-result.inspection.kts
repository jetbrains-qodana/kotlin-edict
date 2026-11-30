import com.intellij.openapi.progress.ProgressManager
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.successfulFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaClassLikeSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedFunctionSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaPropertySymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaFunctionType
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.psi.KtBinaryExpressionWithTypeRHS
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtCallableReferenceExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtPsiUtil
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtTreeVisitorVoid

val firResolvePackage = FqName("org.jetbrains.kotlin.fir.resolve")
val expansionFqName = FqName("org.jetbrains.kotlin.fir.resolve.fullyExpandedType")
val defaultExpansionFqName = FqName("org.jetbrains.kotlin.fir.resolve.expandedConeTypeWithEnsuredPhase")
val genericClassIdFqName = FqName("org.jetbrains.kotlin.fir.types.classId")
val classLikeTypeId = ClassId.topLevel(FqName("org.jetbrains.kotlin.fir.types.ConeClassLikeType"))
val rigidTypeId = ClassId.topLevel(FqName("org.jetbrains.kotlin.fir.types.ConeRigidType"))
val kotlinTypeId = ClassId.topLevel(FqName("org.jetbrains.kotlin.fir.types.ConeKotlinType"))
val firSessionId = ClassId.topLevel(FqName("org.jetbrains.kotlin.fir.FirSession"))
val firTypeAliasId = ClassId.topLevel(FqName("org.jetbrains.kotlin.fir.declarations.FirTypeAlias"))

fun outerExpansion(call: KtCallExpression): KtExpression {
    val qualifier = call.parent as? KtQualifiedExpression
    var expression: KtExpression = if (qualifier?.selectorExpression === call) qualifier else call
    while (true) {
        val parentheses = expression.parent as? KtParenthesizedExpression ?: return expression
        expression = parentheses
    }
}

val classLikeExpansion = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val expansionNames = mutableSetOf(expansionFqName.shortName().asString())
    val accessorNames = mutableSetOf(genericClassIdFqName.shortName().asString())
    for (directive in file.importDirectives) {
        val alias = directive.aliasName ?: continue
        when (directive.importedFqName) {
            expansionFqName -> expansionNames.add(alias)
            genericClassIdFqName -> accessorNames.add(alias)
        }
    }

    file.accept(object : KtTreeVisitorVoid() {
        override fun visitNamedFunction(function: KtNamedFunction) {
            if (file.packageFqName == firResolvePackage && function.parent === file &&
                function.name == "fullyExpandedClassLikeType"
            ) return
            super.visitNamedFunction(function)
        }

        override fun visitCallExpression(call: KtCallExpression) {
            ProgressManager.checkCanceled()
            super.visitCallExpression(call)
            val callee = call.calleeExpression as? KtNameReferenceExpression ?: return
            if (callee.getReferencedName() !in expansionNames || call.lambdaArguments.isNotEmpty()) return
            if (call.valueArguments.size > 2) return

            val expansion = outerExpansion(call)
            val use = expansion.parent
            val castTarget = (use as? KtBinaryExpressionWithTypeRHS)
                ?.takeIf { it.left === expansion && it.operationReference.getReferencedNameElementType() == KtTokens.AS_SAFE }
                ?.right
            val accessor = (use as? KtQualifiedExpression)
                ?.takeIf { it.receiverExpression === expansion }
                ?.selectorExpression as? KtNameReferenceExpression
            if (castTarget == null && accessor?.getReferencedName() !in accessorNames) return

            val matches = analyze(call) {
                val expansionCall = call.resolveToCall()?.successfulFunctionCallOrNull() ?: return@analyze false
                if (expansionCall.symbol.callableId?.asSingleFqName() != expansionFqName) return@analyze false
                if (expansionCall.symbol.receiverParameter?.returnType?.isSubtypeOf(kotlinTypeId) != true) return@analyze false
                if (expansionCall.valueArgumentMapping.size != call.valueArguments.size) return@analyze false
                for ((argument, parameter) in expansionCall.valueArgumentMapping) {
                    val parameterType = parameter.returnType
                    if ((parameterType as? KaClassType)?.classId == firSessionId) continue
                    if (parameterType !is KaFunctionType || parameter.name.asString() != "expandedConeType") return@analyze false

                    val reference = KtPsiUtil.deparenthesize(argument) as? KtCallableReferenceExpression ?: return@analyze false
                    val receiver = reference.receiverExpression
                    val receiverName = ((receiver as? KtQualifiedExpression)?.selectorExpression ?: receiver)
                        as? KtNameReferenceExpression ?: return@analyze false
                    if (receiverName.mainReference.resolveToSymbol() !is KaClassLikeSymbol) return@analyze false
                    val callback = reference.callableReference.mainReference.resolveToSymbol() as? KaNamedFunctionSymbol
                        ?: return@analyze false
                    if (callback.callableId?.asSingleFqName() != defaultExpansionFqName ||
                        (callback.receiverParameter?.returnType as? KaClassType)?.classId != firTypeAliasId
                    ) return@analyze false
                }

                if (castTarget != null) {
                    return@analyze (castTarget.type as? KaClassType)?.classId == classLikeTypeId
                }

                if (accessor == null || !expansionCall.symbol.returnType.isSubtypeOf(rigidTypeId)) return@analyze false
                val property = accessor.mainReference.resolveToSymbol() as? KaPropertySymbol ?: return@analyze false
                property.callableId?.asSingleFqName() == genericClassIdFqName &&
                    (property.receiverParameter?.returnType as? KaClassType)?.classId == kotlinTypeId
            }
            if (matches) {
                inspection.registerProblem(callee, "Use fullyExpandedClassLikeType when only a class-like expansion is needed")
            }
        }
    })
}

listOf(
    InspectionKts(
        id = "general-type-expansion-for-class-like-result",
        language = "kotlin",
        localTool = classLikeExpansion,
        name = "General FIR type expansion for a class-like result",
        htmlDescription = """
            <html><body>
            Reports calls to FIR's <code>fullyExpandedType</code> with the standard expansion logic when the result
            is immediately safely cast to <code>ConeClassLikeType</code>, or when a rigid result is used only to
            read <code>ConeKotlinType.classId</code>. Use <code>fullyExpandedClassLikeType</code> to make the
            class-like requirement explicit, and use <code>?.classId</code> when reading the resulting ID.
            Omitting the expansion callback or explicitly referencing the standard callback is equivalent here.
            The generic <code>classId</code> lookup on a potentially flexible result is not reported because it
            can read the ID from the lower bound of a flexible type.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
