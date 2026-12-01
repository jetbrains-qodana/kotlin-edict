import com.intellij.openapi.progress.ProgressManager
import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.components.containingSymbol
import org.jetbrains.kotlin.analysis.api.components.resolveToCall
import org.jetbrains.kotlin.analysis.api.components.resolveToSymbol
import org.jetbrains.kotlin.analysis.api.resolution.KaExplicitReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.KaImplicitReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.successfulFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.session.analyze as analyzeInContext
import org.jetbrains.kotlin.analysis.api.symbols.KaClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaConstructorSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedFunctionSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaPropertySymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbolModality
import org.jetbrains.kotlin.analysis.api.symbols.symbol
import org.jetbrains.kotlin.analysis.api.types.expandedSymbol
import org.jetbrains.kotlin.analysis.api.types.isUnitType
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.*

fun <T> analyze(element: KtElement, action: KaSession.() -> T): T = analyzeInContext(element, action)

fun unwrap(expression: KtExpression?): KtExpression? = KtPsiUtil.deparenthesize(expression)

fun directCall(expression: KtExpression?): KtCallExpression? = when (val unwrapped = unwrap(expression)) {
    is KtCallExpression -> unwrapped
    is KtDotQualifiedExpression -> unwrapped.selectorExpression as? KtCallExpression
    else -> null
}

fun KtCallExpression.calleeName() = (calleeExpression as? KtNameReferenceExpression)?.getReferencedName()

fun KtCallExpression.singleArgument() = unwrap(valueArguments.singleOrNull()?.getArgumentExpression())

fun KaSession.referenceTarget(expression: KtExpression?) = when (val unwrapped = unwrap(expression)) {
    is KtNameReferenceExpression -> unwrapped.mainReference.resolveToSymbol()
    is KtThisExpression -> unwrapped.instanceReference.mainReference.resolveToSymbol()
    else -> null
}

data class Transfer(
    val target: KtNameReferenceExpression,
    val targetReceiver: KtThisExpression?,
    val source: KtNameReferenceExpression,
    val sourceReceiver: KtNameReferenceExpression,
)

fun directTransfer(statement: KtExpression, parameterName: String): Transfer? {
    val assignment = unwrap(statement) as? KtBinaryExpression ?: return null
    if (assignment.operationToken != KtTokens.EQ) return null
    val left = unwrap(assignment.left)
    val qualifiedLeft = left as? KtDotQualifiedExpression
    val target = (qualifiedLeft?.selectorExpression ?: left) as? KtNameReferenceExpression ?: return null
    val targetReceiver = qualifiedLeft?.let { unwrap(it.receiverExpression) as? KtThisExpression ?: return null }
    val right = unwrap(assignment.right) as? KtDotQualifiedExpression ?: return null
    val source = right.selectorExpression as? KtNameReferenceExpression ?: return null
    val sourceReceiver = unwrap(right.receiverExpression) as? KtNameReferenceExpression ?: return null
    if (target.getReferencedName() != source.getReferencedName() || sourceReceiver.getReferencedName() != parameterName) return null
    return Transfer(target, targetReceiver, source, sourceReceiver)
}

data class CopyHelper(val owner: KtClass, val reportDeclaration: Boolean)

fun copyHelper(function: KtNamedFunction): CopyHelper? {
    val owner = (function.parent as? KtClassBody)?.parent as? KtClass ?: return null
    if (function.receiverTypeReference != null) return null
    val parameterName = function.valueParameters.singleOrNull()?.name ?: return null
    val statements = (function.bodyExpression as? KtBlockExpression)?.statements ?: return null
    val trailingReturn = statements.lastOrNull() as? KtReturnExpression
    val returnedReceiver = trailingReturn?.let {
        unwrap(it.returnedExpression) as? KtThisExpression ?: return null
    }
    val transferCount = statements.size - if (returnedReceiver == null) 0 else 1
    if (transferCount == 0) return null
    val transfers = statements.subList(0, transferCount).map { statement ->
        ProgressManager.checkCanceled()
        directTransfer(statement, parameterName) ?: return null
    }
    return analyze(function) {
        val ownerSymbol = owner.symbol
        val functionSymbol = function.symbol as? KaNamedFunctionSymbol ?: return@analyze null
        val parameter = functionSymbol.valueParameters.singleOrNull() ?: return@analyze null
        if (parameter.returnType.expandedSymbol != ownerSymbol) return@analyze null
        if (returnedReceiver == null) {
            if (!functionSymbol.returnType.isUnitType) return@analyze null
        } else if (referenceTarget(returnedReceiver) != ownerSymbol) {
            return@analyze null
        }
        for (transfer in transfers) {
            ProgressManager.checkCanceled()
            if (referenceTarget(transfer.sourceReceiver) != parameter) return@analyze null
            if (transfer.targetReceiver != null && referenceTarget(transfer.targetReceiver) != ownerSymbol) return@analyze null
            val property = referenceTarget(transfer.target) as? KaPropertySymbol ?: return@analyze null
            if (property.containingSymbol != ownerSymbol || property.isVal || (!property.hasBackingField && !property.isDelegated) ||
                referenceTarget(transfer.source) != property
            ) return@analyze null
        }
        val reportDeclaration = functionSymbol.modality == KaSymbolModality.OPEN &&
                ownerSymbol.modality != KaSymbolModality.FINAL && !function.hasModifier(KtTokens.OVERRIDE_KEYWORD)
        CopyHelper(owner, reportDeclaration)
    }
}

@OptIn(KaExperimentalApi::class)
fun KaSession.constructedClass(call: KtCallExpression): KaClassSymbol? {
    val constructor = call.resolveToCall()?.successfulFunctionCallOrNull()?.symbol as? KaConstructorSymbol ?: return null
    return (constructor.originalConstructorIfTypeAliased ?: constructor).containingSymbol as? KaClassSymbol
}

data class CopyUse(val call: KtCallExpression, val source: KtThisExpression)
data class CopyFinding(val call: KtCallExpression, val declaration: KtNamedFunction)

fun copyUse(call: KtCallExpression, names: Set<String>): CopyUse? {
    if (call.calleeName() !in names) return null
    return CopyUse(call, call.singleArgument() as? KtThisExpression ?: return null)
}

fun KaSession.inheritedCopy(
    use: CopyUse,
    constructed: KaClassSymbol,
    mutator: KaNamedFunctionSymbol,
    helpers: Map<KtNamedFunction, CopyHelper>,
): CopyFinding? {
    val declaration = mutator.psi as? KtNamedFunction ?: return null
    val helper = helpers[declaration] ?: return null
    if (helper.owner.symbol == constructed || referenceTarget(use.source) != constructed) return null
    return CopyFinding(use.call, declaration)
}

fun findCopies(
    qualified: KtDotQualifiedExpression,
    names: Set<String>,
    helpers: Map<KtNamedFunction, CopyHelper>,
): List<CopyFinding> {
    val selector = qualified.selectorExpression as? KtCallExpression ?: return emptyList()
    val constructor = directCall(qualified.receiverExpression) ?: return emptyList()
    val directUse = copyUse(selector, names)
    if (directUse != null) {
        val finding = analyze(selector) {
            val constructed = constructedClass(constructor) ?: return@analyze null
            val mutator = selector.resolveToCall()?.successfulFunctionCallOrNull()?.symbol as? KaNamedFunctionSymbol ?: return@analyze null
            inheritedCopy(directUse, constructed, mutator, helpers)
        }
        if (finding != null) return listOf(finding)
    }
    val name = selector.calleeName()
    if (name != "also" && name != "apply") return emptyList()
    val lambda = selector.singleArgument() as? KtLambdaExpression ?: return emptyList()
    val uses = lambda.bodyExpression?.statements.orEmpty().mapNotNull { statement ->
        ProgressManager.checkCanceled()
        val call = directCall(statement) ?: return@mapNotNull null
        copyUse(call, names)
    }
    if (uses.isEmpty()) return emptyList()
    return analyze(selector) {
        val scopeFunction = selector.resolveToCall()?.successfulFunctionCallOrNull()?.symbol ?: return@analyze emptyList()
        if (scopeFunction.callableId?.asSingleFqName()?.asString() != "kotlin.$name") return@analyze emptyList()
        val constructed = constructedClass(constructor) ?: return@analyze emptyList()
        val lambdaSymbol = lambda.functionLiteral.symbol
        uses.mapNotNull { use ->
            ProgressManager.checkCanceled()
            val call = use.call.resolveToCall()?.successfulFunctionCallOrNull() ?: return@mapNotNull null
            val mutator = call.symbol as? KaNamedFunctionSymbol ?: return@mapNotNull null
            val receiver = call.dispatchReceiver
            val onFreshObject = if (name == "also") {
                val parameter = lambdaSymbol.valueParameters.singleOrNull() ?: return@mapNotNull null
                referenceTarget((receiver as? KaExplicitReceiverValue)?.expression) == parameter
            } else {
                val target = when (receiver) {
                    is KaImplicitReceiverValue -> receiver.symbol
                    is KaExplicitReceiverValue -> referenceTarget(receiver.expression)
                    else -> null
                }
                target != null && (target == lambdaSymbol || target == lambdaSymbol.receiverParameter)
            }
            if (onFreshObject) inheritedCopy(use, constructed, mutator, helpers) else null
        }
    }
}

val copyInheritedStateDuringConstruction = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val helpers = mutableMapOf<KtNamedFunction, CopyHelper>()
    for (function in file.descendantsOfType<KtNamedFunction>()) {
        ProgressManager.checkCanceled()
        helpers[function] = copyHelper(function) ?: continue
    }
    if (helpers.isEmpty()) return@localInspection
    val names = helpers.keys.mapNotNullTo(mutableSetOf()) { it.name }
    val reportedAtCall = mutableSetOf<KtNamedFunction>()
    for (qualified in file.descendantsOfType<KtDotQualifiedExpression>()) {
        ProgressManager.checkCanceled()
        for (finding in findCopies(qualified, names, helpers)) {
            val identifier = finding.call.calleeExpression ?: continue
            inspection.registerProblem(identifier, "Inherited state is copied after construction. Consider a superclass copy constructor.")
            reportedAtCall += finding.declaration
        }
    }
    for ((function, helper) in helpers) {
        ProgressManager.checkCanceled()
        if (!helper.reportDeclaration || function in reportedAtCall) continue
        val identifier = function.nameIdentifier ?: continue
        inspection.registerProblem(identifier, "This overridable method copies state from a peer outside construction. Consider a copy constructor.")
    }
}

listOf(
    InspectionKts(
        id = "copy-inherited-state-during-construction",
        language = "kotlin",
        localTool = copyInheritedStateDuringConstruction,
        name = "State copy separated from construction",
        htmlDescription = """
            <p>Reports an overridable method introduced by a class whose body directly assigns the class's
            mutable properties with backing fields or delegates from the corresponding properties of another
            instance. The method may then return its own receiver for chaining. Also reports calls to
            these same-file copy helpers when a newly constructed subclass instance copies from the current
            instance, including inside standard <code>also</code> and <code>apply</code> blocks. A call finding
            takes precedence over reporting its helper's declaration.</p>
            <p>Consider delegating to a superclass copy constructor so subclass copy paths do not have to
            remember a separate method call to copy superclass state.</p>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
