import com.intellij.openapi.progress.ProgressManager
import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.components.*
import org.jetbrains.kotlin.analysis.api.resolution.KaExplicitReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.KaFunctionCall
import org.jetbrains.kotlin.analysis.api.resolution.successfulFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaConstructorSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedFunctionSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbolVisibility
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaFunctionType
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.analysis.api.types.KaTypeParameterType
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.*

class BoundMethod(val function: KaNamedFunctionSymbol, val receiverType: KaType)

class ParameterEvidence(val parameter: KtParameter) {
    var seen = 0
    var method: BoundMethod? = null
    var absent = false
    var unsupported = false
}

class CallableEvidence(val name: String, val owner: KtClassOrObject?, parameters: List<KtParameter>) {
    val parameters = parameters.mapNotNull { parameter ->
        val name = parameter.name ?: return@mapNotNull null
        if (parameter.isVarArg || parameter.typeReference == null) return@mapNotNull null
        name to ParameterEvidence(parameter)
    }.toMap()
    var calls = 0
    var escapes = false
}

fun KtNamedFunction.isFileLocalCallable(): Boolean =
    (isLocal || hasModifier(KtTokens.PRIVATE_KEYWORD)) && hasBody() && annotationEntries.isEmpty() &&
        !hasModifier(KtTokens.OVERRIDE_KEYWORD) && !hasModifier(KtTokens.OPERATOR_KEYWORD) &&
        !hasModifier(KtTokens.INFIX_KEYWORD) && !hasModifier(KtTokens.ACTUAL_KEYWORD)

fun KtClass.isFileLocalFinalClass(): Boolean =
    (isLocal || hasModifier(KtTokens.PRIVATE_KEYWORD)) && !isInterface() &&
        !isEnum() && !isAnnotation() && !isData() &&
        !hasModifier(KtTokens.OPEN_KEYWORD) && !hasModifier(KtTokens.ABSTRACT_KEYWORD) &&
        !hasModifier(KtTokens.SEALED_KEYWORD) && !hasModifier(KtTokens.EXPECT_KEYWORD) &&
        !hasModifier(KtTokens.ACTUAL_KEYWORD) && annotationEntries.isEmpty()

fun KtExpression?.isLiteralNull(): Boolean = this is KtConstantExpression && text == "null"

fun KtCallExpression.simpleCalleeName(): String? = (calleeExpression as? KtSimpleNameExpression)?.getReferencedName()

@OptIn(KaExperimentalApi::class)
fun KaSession.callableDeclaration(symbol: KaSymbol): KtDeclaration? {
    val original = (symbol as? KaConstructorSymbol)?.originalConstructorIfTypeAliased ?: symbol
    return original.psi as? KtDeclaration
}

@OptIn(KaExperimentalApi::class)
fun KaSession.boundMethod(reference: KtCallableReferenceExpression, owner: KtClassOrObject?): BoundMethod? {
    if (reference.receiverExpression == null) return null
    val resolved = reference.resolveCall() ?: return null
    val function = resolved.symbol as? KaNamedFunctionSymbol ?: return null
    when (function.visibility) {
        KaSymbolVisibility.PUBLIC, KaSymbolVisibility.INTERNAL -> Unit
        KaSymbolVisibility.PRIVATE -> if (owner == null || function.containingDeclaration?.psi != owner) return null
        else -> return null
    }
    if (resolved.extensionReceiver != null) return null
    val receiver = resolved.dispatchReceiver as? KaExplicitReceiverValue ?: return null
    val receiverType = receiver.type.fullyExpandedType
    when (receiverType) {
        is KaClassType -> Unit
        is KaTypeParameterType -> {
            if (receiverType.symbol.upperBounds.singleOrNull()?.fullyExpandedType !is KaClassType) return null
        }
        else -> return null
    }
    return BoundMethod(function, receiverType)
}

fun KaSession.observe(
    evidence: ParameterEvidence,
    expression: KtExpression,
    type: KaFunctionType,
    owner: KtClassOrObject?,
) {
    if (evidence.unsupported) return
    evidence.seen++
    val argument = KtPsiUtil.deparenthesize(expression)
    if ((type.isMarkedNullable && argument.isLiteralNull()) ||
        (type.returnType.isMarkedNullable && argument is KtLambdaExpression &&
            KtPsiUtil.deparenthesize(argument.bodyExpression?.statements?.singleOrNull()).isLiteralNull())
    ) {
        evidence.absent = true
        return
    }

    val method = (argument as? KtCallableReferenceExpression)?.let { boundMethod(it, owner) }
    val previous = evidence.method
    if (method == null || (previous != null &&
            (method.function != previous.function || !method.receiverType.semanticallyEquals(previous.receiverType)))
    ) {
        evidence.unsupported = true
    } else {
        evidence.method = method
    }
}

val invariantCallbacks = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val declarations = mutableMapOf<KtDeclaration, CallableEvidence>()
    val classes = mutableMapOf<KtClass, CallableEvidence>()
    val calls = mutableListOf<KtCallExpression>()
    val delegations = mutableListOf<KtConstructorDelegationCall>()
    val references = mutableListOf<KtCallableReferenceExpression>()
    val aliases = mutableListOf<KtTypeAlias>()

    for (element in file.descendantsOfType<KtElement>()) {
        ProgressManager.checkCanceled()
        when (element) {
            is KtNamedFunction -> if (element.isFileLocalCallable() && element.valueParameters.isNotEmpty()) {
                val name = element.name ?: continue
                val owner = (element.parent as? KtClassBody)?.parent as? KtClassOrObject
                val evidence = CallableEvidence(name, owner, element.valueParameters)
                if (evidence.parameters.isNotEmpty()) declarations[element] = evidence
            }
            is KtClass -> if (element.isFileLocalFinalClass()) {
                val name = element.name ?: continue
                val constructor = element.primaryConstructor ?: continue
                val evidence = CallableEvidence(name, element, constructor.valueParameters)
                if (evidence.parameters.isNotEmpty()) {
                    classes[element] = evidence
                    declarations[constructor] = evidence
                }
            }
            is KtCallExpression -> calls.add(element)
            is KtConstructorDelegationCall -> delegations.add(element)
            is KtCallableReferenceExpression -> references.add(element)
            is KtTypeAlias -> aliases.add(element)
        }
    }
    if (declarations.isEmpty()) return@localInspection
    val byName = declarations.values.groupBy { it.name }
    val importAliases = file.importDirectives.mapNotNull { directive ->
        val alias = directive.aliasName ?: return@mapNotNull null
        val original = directive.importedFqName?.shortName()?.asString() ?: return@mapNotNull null
        alias to original
    }.toMap()
    val usedNames = mutableSetOf<String>()
    if (classes.isNotEmpty() && aliases.isNotEmpty()) {
        fun recordName(name: String) {
            usedNames.add(name)
            importAliases[name]?.let { usedNames.add(it) }
        }
        for (call in calls) {
            ProgressManager.checkCanceled()
            call.simpleCalleeName()?.let { recordName(it) }
        }
        for (reference in references) {
            ProgressManager.checkCanceled()
            recordName(reference.callableReference.getReferencedName())
        }
    }

    val problems = analyze(file) {
        val aliasTargets = mutableMapOf<String, MutableSet<CallableEvidence>>()
        if (classes.isNotEmpty()) for (alias in aliases) {
            ProgressManager.checkCanceled()
            val name = alias.name ?: continue
            if (name !in usedNames) continue
            val target = alias.getTypeReference()?.type?.expandedSymbol?.psi as? KtClass ?: continue
            val candidate = classes[target] ?: continue
            aliasTargets.getOrPut(name) { mutableSetOf() }.add(candidate)
        }
        val unknownNames = mutableSetOf<String>()
        fun relevant(name: String): Boolean = name in byName || name in aliasTargets ||
            importAliases[name]?.let { it in byName || it in aliasTargets } == true

        for (reference in references) {
            ProgressManager.checkCanceled()
            val name = reference.callableReference.getReferencedName()
            if (!relevant(name)) continue
            val target = reference.callableReference.mainReference.resolveToSymbol()
            if (target == null) {
                unknownNames.add(name)
            } else {
                val declaration = callableDeclaration(target) ?: continue
                (declarations[declaration] ?: classes[declaration])?.escapes = true
            }
        }

        val knownTypes = mutableMapOf<KtParameter, KaFunctionType?>()
        fun observeCall(evidence: CallableEvidence, resolved: KaFunctionCall<*>) {
            if (evidence.escapes) return
            evidence.calls++
            for ((argument, signature) in resolved.valueArgumentMapping) {
                ProgressManager.checkCanceled()
                val parameter = evidence.parameters[signature.symbol.name.asString()] ?: continue
                if (parameter.unsupported) continue
                val type = knownTypes.getOrPut(parameter.parameter) {
                    parameter.parameter.typeReference?.type?.fullyExpandedType as? KaFunctionType
                }
                if (type == null || type.receiverType != null) {
                    parameter.unsupported = true
                    continue
                }
                observe(parameter, argument, type, evidence.owner)
            }
        }
        for (call in calls) {
            ProgressManager.checkCanceled()
            val name = call.simpleCalleeName() ?: continue
            if (!relevant(name)) continue
            val resolved = call.resolveToCall()?.successfulFunctionCallOrNull()
            if (resolved == null) {
                unknownNames.add(name)
                continue
            }
            val declaration = callableDeclaration(resolved.symbol) ?: continue
            val evidence = declarations[declaration] ?: classes[declaration] ?: continue
            observeCall(evidence, resolved)
        }
        for (delegation in delegations) {
            ProgressManager.checkCanceled()
            val secondary = delegation.parent as? KtSecondaryConstructor ?: continue
            val owner = (secondary.parent as? KtClassBody)?.parent as? KtClass ?: continue
            val primaryEvidence = classes[owner] ?: continue
            if (primaryEvidence.escapes) continue
            if (!delegation.isCallToThis) {
                primaryEvidence.escapes = true
                continue
            }
            val resolved = delegation.resolveToCall()?.successfulFunctionCallOrNull()
            val declaration = resolved?.let { callableDeclaration(it.symbol) }
            if (resolved == null || declaration == null) {
                primaryEvidence.escapes = true
            } else if (declarations[declaration] == primaryEvidence) {
                observeCall(primaryEvidence, resolved)
            }
        }

        val unknownBaseNames = unknownNames.toMutableSet()
        for (name in unknownNames) {
            ProgressManager.checkCanceled()
            val original = importAliases[name] ?: continue
            unknownBaseNames.add(original)
        }
        for (name in unknownBaseNames) {
            ProgressManager.checkCanceled()
            for (candidate in aliasTargets[name].orEmpty()) candidate.escapes = true
        }

        buildList {
            for (evidence in declarations.values) {
                ProgressManager.checkCanceled()
                if (evidence.escapes || evidence.name in unknownBaseNames || evidence.calls == 0) continue
                for (parameter in evidence.parameters.values) {
                    val method = parameter.method ?: continue
                    if (parameter.unsupported || parameter.seen != evidence.calls) continue
                    val methodName = method.function.name.asString()
                    val supplied = if (parameter.absent) "either bind '$methodName' or use a null alternative" else "all bind '$methodName'"
                    add(parameter.parameter to "Direct calls $supplied for this parameter; consider passing the receiver instead")
                }
            }
        }
    }
    for ((parameter, message) in problems) {
        inspection.registerProblem(parameter.nameIdentifier ?: parameter, message)
    }
}

listOf(
    InspectionKts(
        id = "invariant-bound-method-callback-instead-of-receiver",
        language = "kotlin",
        localTool = invariantCallbacks,
        name = "Invariant bound method passed as callback",
        htmlDescription = """
            <p>Reports callback parameters of file-local Kotlin functions and constructors when the resolved direct
            calls and constructor delegations all bind the same member method on receivers of the same type. The
            check also allows an explicit null callback or a lambda that only returns null, as long as some call
            binds the method.</p>
            <p>Consider passing the receiver instead of selecting the method at each call site. When the callback
            is absent, a nullable receiver can express that case.</p>
        """.trimIndent(),
        level = HighlightDisplayLevel.WEAK_WARNING,
    ),
)
