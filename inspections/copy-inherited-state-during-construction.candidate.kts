import com.intellij.openapi.progress.ProgressManager
import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.components.containingSymbol
import org.jetbrains.kotlin.analysis.api.components.resolveToCall
import org.jetbrains.kotlin.analysis.api.components.resolveToSymbol
import org.jetbrains.kotlin.analysis.api.resolution.KaExplicitReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.KaImplicitReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.successfulFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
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

fun unwrap(expression: KtExpression?): KtExpression? = KtPsiUtil.deparenthesize(expression)

fun selectorCall(expression: KtExpression?): KtCallExpression? = when (val unwrapped = unwrap(expression)) {
    is KtCallExpression -> unwrapped
    is KtDotQualifiedExpression -> unwrapped.selectorExpression as? KtCallExpression
    else -> null
}

fun KaSession.target(expression: KtExpression?) = when (val unwrapped = unwrap(expression)) {
    is KtThisExpression -> unwrapped.instanceReference.mainReference.resolveToSymbol()
    is KtNameReferenceExpression -> unwrapped.mainReference.resolveToSymbol()
    else -> null
}

data class CopyAssignment(
    val destination: KtNameReferenceExpression,
    val destinationReceiver: KtThisExpression?,
    val source: KtNameReferenceExpression,
    val sourceReceiver: KtNameReferenceExpression,
)

fun directCopy(statement: KtExpression, parameterName: String): CopyAssignment? {
    val assignment = statement as? KtBinaryExpression ?: return null
    if (assignment.operationToken != KtTokens.EQ) return null
    val left = unwrap(assignment.left)
    val qualifiedLeft = left as? KtDotQualifiedExpression
    val receiver = if (qualifiedLeft != null) unwrap(qualifiedLeft.receiverExpression) as? KtThisExpression ?: return null else null
    val destination = (qualifiedLeft?.selectorExpression ?: left) as? KtNameReferenceExpression ?: return null
    val right = unwrap(assignment.right) as? KtDotQualifiedExpression ?: return null
    val source = right.selectorExpression as? KtNameReferenceExpression ?: return null
    if (destination.getReferencedName() != source.getReferencedName()) return null
    val sourceReceiver = unwrap(right.receiverExpression) as? KtNameReferenceExpression ?: return null
    if (sourceReceiver.getReferencedName() != parameterName) return null
    return CopyAssignment(destination, receiver, source, sourceReceiver)
}

fun copyMutatorIsOverridable(function: KtNamedFunction): Boolean? {
    val owner = (function.parent as? KtClassBody)?.parent as? KtClass ?: return null
    if (function.receiverTypeReference != null) return null
    val parameter = function.valueParameters.singleOrNull() ?: return null
    val name = parameter.name ?: return null
    val statements = (function.bodyExpression as? KtBlockExpression)?.statements ?: return null
    if (statements.isEmpty()) return null
    val copies = statements.map {
        ProgressManager.checkCanceled()
        directCopy(it, name) ?: return null
    }
    return analyze(function) {
        val ownerSymbol = owner.symbol
        val functionSymbol = function.symbol as? KaNamedFunctionSymbol ?: return@analyze null
        val sourceParameter = functionSymbol.valueParameters.singleOrNull() ?: return@analyze null
        if (sourceParameter.returnType.expandedSymbol != ownerSymbol || !functionSymbol.returnType.isUnitType) return@analyze null
        for (copy in copies) {
            ProgressManager.checkCanceled()
            if (target(copy.sourceReceiver) != sourceParameter) return@analyze null
            if (copy.destinationReceiver != null && target(copy.destinationReceiver) != ownerSymbol) return@analyze null
            val destination = target(copy.destination) as? KaPropertySymbol ?: return@analyze null
            if (destination.isVal || destination.receiverParameter != null || target(copy.source) != destination) return@analyze null
        }
        functionSymbol.modality == KaSymbolModality.OPEN
    }
}

fun KtCallExpression.singleArgument(): KtExpression? = unwrap(valueArguments.singleOrNull()?.getArgumentExpression())

data class CopyUse(val invocation: KtCallExpression, val source: KtThisExpression)

fun copyUse(call: KtCallExpression): CopyUse? = CopyUse(call, call.singleArgument() as? KtThisExpression ?: return null)

data class CopyFinding(val call: KtCallExpression, val declaration: KtNamedFunction)

@OptIn(KaExperimentalApi::class)
fun KaSession.constructedClass(constructor: KtCallExpression): KaClassSymbol? {
    val constructed = constructor.resolveToCall()?.successfulFunctionCallOrNull()?.symbol as? KaConstructorSymbol ?: return null
    return (constructed.originalConstructorIfTypeAliased ?: constructed).containingSymbol as? KaClassSymbol
}

fun KaSession.peerCopy(
    constructedClass: KaClassSymbol,
    use: CopyUse,
    mutator: KaNamedFunctionSymbol,
    copyMutators: Set<KtNamedFunction>,
): CopyFinding? {
    val declaration = mutator.psi as? KtNamedFunction ?: return null
    if (declaration !in copyMutators || target(use.source) != constructedClass) return null
    val declaredOwner = ((declaration.parent as? KtClassBody)?.parent as? KtClass)?.symbol ?: return null
    if (declaredOwner == constructedClass) return null
    return CopyFinding(use.invocation, declaration)
}

fun postConstructionCopies(
    construction: KtDotQualifiedExpression,
    names: Set<String>,
    copyMutators: Set<KtNamedFunction>,
): List<CopyFinding> {
    val constructor = selectorCall(construction.receiverExpression) ?: return emptyList()
    val selector = construction.selectorExpression as? KtCallExpression ?: return emptyList()
    val name = (selector.calleeExpression as? KtNameReferenceExpression)?.getReferencedName() ?: return emptyList()
    if (name in names) {
        val use = copyUse(selector)
        if (use != null) {
            val finding = analyze(selector) {
                val constructed = constructedClass(constructor) ?: return@analyze null
                val mutator = selector.resolveToCall()?.successfulFunctionCallOrNull()?.symbol as? KaNamedFunctionSymbol ?: return@analyze null
                peerCopy(constructed, use, mutator, copyMutators)
            }
            if (finding != null) return listOf(finding)
        }
    }
    if (name != "also" && name != "apply") return emptyList()
    val lambda = selector.singleArgument() as? KtLambdaExpression ?: return emptyList()
    val uses = lambda.bodyExpression?.statements.orEmpty().mapNotNull { statement ->
        ProgressManager.checkCanceled()
        val invocation = selectorCall(statement) ?: return@mapNotNull null
        val invocationName = (invocation.calleeExpression as? KtNameReferenceExpression)?.getReferencedName()
        if (invocationName !in names) return@mapNotNull null
        copyUse(invocation)
    }
    if (uses.isEmpty()) return emptyList()
    return analyze(selector) {
        val scopeFunction = selector.resolveToCall()?.successfulFunctionCallOrNull()?.symbol ?: return@analyze emptyList()
        if (scopeFunction.callableId?.asSingleFqName()?.asString() != "kotlin.$name") return@analyze emptyList()
        val constructed = constructedClass(constructor) ?: return@analyze emptyList()
        val lambdaSymbol = lambda.functionLiteral.symbol
        uses.mapNotNull { use ->
            ProgressManager.checkCanceled()
            val call = use.invocation.resolveToCall()?.successfulFunctionCallOrNull() ?: return@mapNotNull null
            val mutator = call.symbol as? KaNamedFunctionSymbol ?: return@mapNotNull null
            val receiver = call.dispatchReceiver
            val receiverMatches = if (name == "also") {
                val parameter = lambdaSymbol.valueParameters.singleOrNull() ?: return@mapNotNull null
                target((receiver as? KaExplicitReceiverValue)?.expression) == parameter
            } else {
                when (receiver) {
                    is KaImplicitReceiverValue -> receiver.symbol == lambdaSymbol || receiver.symbol == lambdaSymbol.receiverParameter
                    is KaExplicitReceiverValue -> {
                        val target = target(receiver.expression)
                        target != null && (target == lambdaSymbol || target == lambdaSymbol.receiverParameter)
                    }
                    else -> false
                }
            }
            if (receiverMatches) peerCopy(constructed, use, mutator, copyMutators) else null
        }
    }
}

val copyInheritedStateDuringConstruction = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val copyMutators = mutableSetOf<KtNamedFunction>()
    val overridableMutators = mutableSetOf<KtNamedFunction>()
    for (function in file.descendantsOfType<KtNamedFunction>()) {
        ProgressManager.checkCanceled()
        val overridable = copyMutatorIsOverridable(function) ?: continue
        copyMutators.add(function)
        if (overridable) overridableMutators.add(function)
    }
    if (copyMutators.isEmpty()) return@localInspection
    val names = copyMutators.mapNotNullTo(mutableSetOf()) { it.name }
    for (qualified in file.descendantsOfType<KtDotQualifiedExpression>()) {
        ProgressManager.checkCanceled()
        for (finding in postConstructionCopies(qualified, names, copyMutators)) {
            val identifier = finding.call.calleeExpression ?: continue
            inspection.registerProblem(identifier, "This call copies inherited state after construction. Consider delegating to a superclass copy constructor.")
            overridableMutators.remove(finding.declaration)
        }
    }
    for (function in overridableMutators) {
        ProgressManager.checkCanceled()
        val identifier = function.nameIdentifier ?: continue
        inspection.registerProblem(identifier, "This overridable method copies properties from a peer outside construction. Consider a copy constructor.")
    }
}

listOf(
    InspectionKts(
        id = "copy-inherited-state-during-construction",
        language = "kotlin",
        localTool = copyInheritedStateDuringConstruction,
        name = "State copy separated from construction",
        htmlDescription = """
            <p>Reports overridable methods that copy properties directly from another instance of the same class,
            and calls to inherited copy methods declared in the same file on a freshly constructed peer.
            When both are present in the same file, the call is reported instead of its declaration.</p>
            <p>A subclass can forget to call a separate copy method. Consider using a superclass copy constructor
            so the superclass initializes its own state during construction.</p>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
