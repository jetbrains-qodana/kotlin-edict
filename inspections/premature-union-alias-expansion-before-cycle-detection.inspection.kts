import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiElement
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.successfulFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedFunctionSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaPropertySymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaValueParameterSymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.*

fun KaType?.className(): String? = (this as? KaClassType)?.classId?.shortClassName?.asString()

fun KtExpression?.unwrapped(): KtExpression? = KtPsiUtil.deparenthesize(this)

fun KtExpression?.resultExpression(): KtExpression? {
    val expression = unwrapped()
    val result = if (expression is KtBlockExpression) expression.statements.lastOrNull().unwrapped() else expression
    return if (result is KtReturnExpression) result.returnedExpression.unwrapped() else result
}

fun KtExpression?.resultCall(): KtCallExpression? = when (val expression = resultExpression()) {
    is KtCallExpression -> expression
    is KtQualifiedExpression -> expression.selectorExpression as? KtCallExpression
    else -> null
}

fun KtCallExpression.calleeName(): String? = (calleeExpression as? KtNameReferenceExpression)?.getReferencedName()

fun KaSession.functionSymbol(call: KtCallExpression): KaNamedFunctionSymbol? =
    call.resolveToCall()?.successfulFunctionCallOrNull()?.symbol as? KaNamedFunctionSymbol

fun KtTypeReference?.mentionsType(name: String): Boolean = (this?.typeElement as? KtUserType)?.referencedName == name

fun KtWhenEntry.testedType(): KtTypeReference? =
    (conditions.singleOrNull() as? KtWhenConditionIsPattern)?.takeUnless { it.isNegated }?.typeReference

fun KtWhenExpression.testsReceiver(): Boolean {
    val subject = subjectExpression
    return ((subject as? KtProperty)?.initializer ?: subject).unwrapped() is KtThisExpression
}

fun KtExpression?.testedReceiverType(outcome: Boolean): KtTypeReference? {
    val test = unwrapped() as? KtIsExpression ?: return null
    return test.typeReference?.takeIf { outcome != test.isNegated && test.leftHandSide.unwrapped() is KtThisExpression }
}

fun KtLambdaExpression.mapsUnionComponents(): Boolean {
    val argument = parent as? KtValueArgument ?: return false
    val call = (if (argument is KtLambdaArgument) argument.parent else argument.parent?.parent) as? KtCallExpression ?: return false
    if (call.calleeName() !in setOf("map", "mapTo")) return false
    val mapping = call.parent as? KtQualifiedExpression ?: return false
    if (mapping.selectorExpression != call) return false
    val types = (mapping.receiverExpression.unwrapped() as? KtQualifiedExpression)?.selectorExpression
        as? KtNameReferenceExpression ?: return false
    if (types.getReferencedName() != "types") return false
    return analyze(call) {
        val property = types.mainReference.resolveToSymbol() as? KaPropertySymbol ?: return@analyze false
        property.callableId?.classId?.shortClassName?.asString() == "FirUnionTypeRef" &&
            functionSymbol(call)?.callableId?.packageName?.asString() == "kotlin.collections"
    }
}

fun KtCallExpression.expandsMappedComponent(
    lambda: KtLambdaExpression,
    unionMappings: MutableMap<KtLambdaExpression, Boolean>,
): Boolean {
    val expansion = parent as? KtQualifiedExpression ?: return false
    if (expansion.selectorExpression != this) return false
    val conversion = expansion.receiverExpression.unwrapped() as? KtQualifiedExpression ?: return false
    val coneType = conversion.selectorExpression as? KtNameReferenceExpression ?: return false
    if (coneType.getReferencedName() !in setOf("coneType", "coneTypeOrNull")) return false
    val component = conversion.receiverExpression.unwrapped() as? KtNameReferenceExpression ?: return false
    if (!unionMappings.getOrPut(lambda) { lambda.mapsUnionComponents() }) return false
    return analyze(component) {
        val parameter = lambda.functionLiteral.symbol.valueParameters.singleOrNull() ?: return@analyze false
        if (parameter.returnType.className() != "FirTypeRef" || component.mainReference.resolveToSymbol() != parameter) {
            return@analyze false
        }
        val property = coneType.mainReference.resolveToSymbol() as? KaPropertySymbol ?: return@analyze false
        property.receiverParameter?.returnType.className() == "FirTypeRef" && property.returnType.className() == "ConeKotlinType"
    }
}

fun impliesExpansionDisabled(condition: KtExpression?, outcome: Boolean, function: KtNamedFunction): Boolean {
    ProgressManager.checkCanceled()
    return when (val expression = condition.unwrapped()) {
        is KtNameReferenceExpression -> {
            !outcome && expression.getReferencedName() in setOf("expandTypeAliases", "expandUnionComponents") && analyze(expression) {
                val symbol = expression.mainReference.resolveToSymbol() as? KaValueParameterSymbol ?: return@analyze false
                val parameter = symbol.psi as? KtParameter ?: return@analyze false
                parameter.parent?.parent == function && symbol.returnType.isBooleanType
            }
        }
        is KtPrefixExpression -> expression.operationToken == KtTokens.EXCL &&
            impliesExpansionDisabled(expression.baseExpression, !outcome, function)
        is KtBinaryExpression -> when (expression.operationToken) {
            KtTokens.ANDAND -> outcome && (impliesExpansionDisabled(expression.left, true, function) ||
                impliesExpansionDisabled(expression.right, true, function))
            KtTokens.OROR -> !outcome && (impliesExpansionDisabled(expression.left, false, function) ||
                impliesExpansionDisabled(expression.right, false, function))
            else -> false
        }
        else -> false
    }
}

fun KaNamedFunctionSymbol.isSupplierExpansion(): Boolean =
    name.asString() == "expansionForTypeAlias" &&
        callableId?.classId?.shortClassName?.asString() == "SupertypeSupplier" &&
        valueParameters.size == 2 && valueParameters[0].returnType.className() == "FirTypeAlias" &&
        valueParameters[1].returnType.className() == "FirSession"

fun KtNamedFunction.requestsDirectAliasExpansion(): Boolean {
    val body = bodyExpression ?: return false
    val statements = (body as? KtBlockExpression)?.statements ?: listOf(body)
    return statements.any { statement ->
        ProgressManager.checkCanceled()
        val operand = when (statement) {
            is KtProperty -> statement.initializer
            is KtReturnExpression -> statement.returnedExpression
            else -> statement
        }.unwrapped()
        val expression = if (operand is KtBinaryExpression && operand.operationToken == KtTokens.ELVIS) operand.left else operand
        val directCall = expression.resultCall() ?: return@any false
        if (directCall.calleeName() != "directExpansionType") return@any false
        val callback = directCall.lambdaArguments.singleOrNull()?.getLambdaExpression() ?: return@any false
        val supplierCall = callback.bodyExpression.resultCall() ?: return@any false
        if (supplierCall.calleeName() != "expansionForTypeAlias") return@any false
        analyze(directCall) {
            val directSymbol = functionSymbol(directCall)
            directSymbol?.receiverParameter?.returnType.className() == "ConeClassLikeType" &&
                functionSymbol(supplierCall)?.isSupplierExpansion() == true
        }
    }
}

fun KtCallExpression.requestsAliasExpansion(summaries: MutableMap<KtNamedFunction, Boolean>): Boolean {
    val name = calleeName() ?: return false
    val result = analyze(this) {
        val symbol = functionSymbol(this@requestsAliasExpansion) ?: return@analyze false to null
        if (symbol.receiverParameter?.returnType.className() != "ConeKotlinType" ||
            symbol.returnType.className() != "ConeKotlinType"
        ) return@analyze false to null
        if (name == "fullyExpandedType" && symbol.callableId?.packageName?.asString() == "org.jetbrains.kotlin.fir.resolve") {
            return@analyze true to null
        }
        val declaration = symbol.psi as? KtNamedFunction
        val sameFileHelper = declaration?.takeIf {
            it.containingFile == containingFile && symbol.valueParameters.any { parameter ->
                parameter.returnType.className() == "SupertypeSupplier"
            }
        }
        false to sameFileHelper
    }
    return result.first || result.second?.let { summaries.getOrPut(it) { it.requestsDirectAliasExpansion() } } == true
}

fun richErrorReexpansion(branch: KtExpression?, testedType: KtTypeReference?, function: KtNamedFunction): KtCallExpression? {
    if (function.name != "isBoundedByRichError") return null
    val type = testedType?.takeIf { it.mentionsType("FirTypeAliasSymbol") } ?: return null
    val result = branch.resultExpression()
    val classification = ((result as? KtBinaryExpression)?.let {
        if (it.operationToken == KtTokens.EQEQ || it.operationToken == KtTokens.EXCLEQ) it.left.unwrapped() else null
    } ?: result) as? KtQualifiedExpression ?: return null
    val classificationCall = classification.selectorExpression as? KtCallExpression ?: return null
    if (classificationCall.calleeName() !in setOf("isBoundedByRichError", "isNonRichError")) return null
    val supplierCall = classification.receiverExpression.resultCall() ?: return null
    if (supplierCall.calleeName() != "expansionForTypeAlias") return null
    return analyze(classificationCall) {
        val owner = function.symbol as? KaNamedFunctionSymbol ?: return@analyze null
        val classifier = functionSymbol(classificationCall) ?: return@analyze null
        supplierCall.takeIf {
            type.type.className() == "FirTypeAliasSymbol" && owner.returnType.isBooleanType &&
                owner.receiverParameter?.returnType.className() == "FirClassifierSymbol" &&
                classifier.returnType.isBooleanType && classifier.receiverParameter?.returnType.className() == "ConeKotlinType" &&
                functionSymbol(supplierCall)?.isSupplierExpansion() == true
        }
    }
}

val inspectionTool = localInspection { psiFile, inspection ->
    if (psiFile !is KtFile) return@localInspection
    val summaries = mutableMapOf<KtNamedFunction, Boolean>()
    val unionMappings = mutableMapOf<KtLambdaExpression, Boolean>()
    val receiverDispatchers = mutableMapOf<KtWhenExpression, Boolean>()
    psiFile.accept(object : KtTreeVisitorVoid() {
        private var function: KtNamedFunction? = null
        private var lambda: KtLambdaExpression? = null

        private fun reportRichErrorReexpansion(branch: KtExpression?, testedType: KtTypeReference?, owner: KtNamedFunction) {
            richErrorReexpansion(branch, testedType, owner)?.calleeExpression?.let {
                inspection.registerProblem(it, "Rich-error classification requests another expansion of an alias symbol.")
            }
        }

        override fun visitElement(element: PsiElement) {
            ProgressManager.checkCanceled()
            super.visitElement(element)
        }

        override fun visitNamedFunction(declaration: KtNamedFunction) {
            val previousFunction = function
            val previousLambda = lambda
            function = declaration
            lambda = null
            super.visitNamedFunction(declaration)
            function = previousFunction
            lambda = previousLambda
        }

        override fun visitLambdaExpression(expression: KtLambdaExpression) {
            val previousLambda = lambda
            lambda = expression
            super.visitLambdaExpression(expression)
            lambda = previousLambda
        }

        override fun visitWhenEntry(entry: KtWhenEntry) {
            val owner = function
            if (owner?.name == "isBoundedByRichError") {
                val testedType = entry.testedType()
                val dispatcher = entry.parent as? KtWhenExpression
                if (testedType.mentionsType("FirTypeAliasSymbol") && dispatcher != null &&
                    receiverDispatchers.getOrPut(dispatcher) { dispatcher.testsReceiver() }
                ) {
                    reportRichErrorReexpansion(entry.expression, testedType, owner)
                }
            }
            super.visitWhenEntry(entry)
        }

        override fun visitIfExpression(expression: KtIfExpression) {
            val owner = function
            val componentMapping = lambda
            val isRichErrorClassifier = owner?.name == "isBoundedByRichError"
            if (owner != null && (componentMapping != null || isRichErrorClassifier)) {
                for (outcome in listOf(true, false)) {
                    val branch = if (outcome) expression.then else expression.`else`
                    if (isRichErrorClassifier) {
                        reportRichErrorReexpansion(branch, expression.condition.testedReceiverType(outcome), owner)
                    }
                    if (componentMapping == null) continue
                    val call = branch.resultCall() ?: continue
                    if (impliesExpansionDisabled(expression.condition, outcome, owner) &&
                        call.expandsMappedComponent(componentMapping, unionMappings) &&
                        call.requestsAliasExpansion(summaries)
                    ) {
                        call.calleeExpression?.let {
                            inspection.registerProblem(it, "Union component requests alias expansion with expansion disabled.")
                        }
                    }
                }
            }
            super.visitIfExpression(expression)
        }
    })
}

listOf(
    InspectionKts(
        id = "premature-union-alias-expansion-before-cycle-detection",
        localTool = inspectionTool,
        language = "kotlin",
        name = "Premature FIR union type-alias expansion",
        htmlDescription = """
            <html><body>
            <p>Reports alias expansion of a directly mapped FIR union component in a branch where expansion is disabled,
            and rich-error classification that explicitly expands an alias symbol to classify its expansion again.</p>
            <p>Supertype cycle detection needs the original alias edges. Leave components unexpanded in the first pass
            and defer expansion-dependent rich-error validation until the pass that resolves non-cyclic unions.</p>
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
