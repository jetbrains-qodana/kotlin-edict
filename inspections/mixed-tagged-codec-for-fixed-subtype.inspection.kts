import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.singleFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.symbols.KaConstructorSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedClassSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedFunctionSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbolModality
import org.jetbrains.kotlin.analysis.api.symbols.KaValueParameterSymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.isMarkedNullable
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.psi.*

data class DispatchSite(val owner: KtNamedFunction, val wrappers: List<KtCallExpression>)
data class Dispatch(val cases: Map<ClassId, KtNamedFunction>)
data class PayloadCall(val call: KtCallExpression, val receiver: KtNameReferenceExpression?, val castType: KtTypeReference?)
data class HandlerTarget(val declaration: KtNamedFunction, val receiver: KtParameter?)

fun KtCallExpression.calleeName() = (calleeExpression as? KtNameReferenceExpression)?.getReferencedName()

fun KaSession.callSymbol(call: KtCallExpression): KaSymbol? {
    call.resolveToCall()?.singleFunctionCallOrNull() ?: return null
    val callee = call.calleeExpression as? KtNameReferenceExpression ?: return null
    return callee.mainReference.resolveToSymbol()
}

fun KaSession.function(call: KtCallExpression) = callSymbol(call) as? KaNamedFunctionSymbol

val dataInputReads = setOf("readBoolean", "readByte", "readUnsignedByte", "readShort", "readUnsignedShort", "readChar", "readInt", "readLong")
val byteBufferReads = setOf("get", "getChar", "getShort", "getInt", "getLong")

fun KaSession.consumesScalar(call: KtCallExpression): Boolean {
    if (call.valueArguments.isNotEmpty() || call.lambdaArguments.isNotEmpty()) return false
    val name = call.calleeName() ?: return false
    if (name !in dataInputReads && name !in byteBufferReads && name != "read") return false
    val symbol = function(call) ?: return false
    if (symbol.valueParameters.isNotEmpty()) return false
    val id = symbol.callableId ?: return false
    val declaredName = id.callableName.asString()
    return when (id.classId?.asFqNameString()) {
        "java.io.DataInput", "java.io.DataInputStream", "java.io.RandomAccessFile" -> declaredName in dataInputReads
        "java.io.InputStream" -> declaredName == "read"
        "java.nio.ByteBuffer" -> declaredName in byteBufferReads
        else -> false
    }
}

fun KaSession.localHandler(call: KtCallExpression, owner: KtNamedFunction): KaNamedFunctionSymbol? {
    val symbol = function(call) ?: return null
    val declaration = symbol.psi as? KtNamedFunction ?: return null
    return symbol.takeIf {
        declaration != owner && declaration.parent == owner.parent &&
            symbol.modality == KaSymbolModality.FINAL && symbol.receiverParameter == null
    }
}

fun KaSession.fixedClass(type: KaClassType?): ClassId? {
    if (type == null || type.isMarkedNullable || type.typeArguments.isNotEmpty()) return null
    val symbol = type.symbol as? KaNamedClassSymbol ?: return null
    return type.classId.takeIf { symbol.modality == KaSymbolModality.FINAL }
}

fun dispatchSite(dispatch: KtWhenExpression, singleStatement: (KtBlockExpression) -> KtExpression?): DispatchSite? {
    val wrappers = mutableListOf<KtCallExpression>()
    var current: KtExpression = dispatch
    repeat(3) {
        val parent = current.parent
        if (parent is KtNamedFunction && parent.bodyExpression == current) return DispatchSite(parent, wrappers)
        if (parent !is KtBlockExpression || singleStatement(parent) != current) return null
        val blockOwner = parent.parent
        if (blockOwner is KtNamedFunction && blockOwner.bodyExpression == parent) return DispatchSite(blockOwner, wrappers)
        val lambda = (blockOwner as? KtFunctionLiteral)?.parent as? KtLambdaExpression ?: return null
        val arg = lambda.parent as? KtLambdaArgument ?: return null
        val wrapper = arg.parent as? KtCallExpression ?: return null
        if (wrapper.lambdaArguments.singleOrNull() != arg || wrapper.calleeName() == null) return null
        wrappers.add(wrapper)
        current = wrapper
    }
    return null
}

fun KaSession.summarize(
    dispatch: KtWhenExpression,
    site: DispatchSite,
    singleStatement: (KtBlockExpression) -> KtExpression?,
): Dispatch? {
    val subject = dispatch.subjectExpression ?: return null
    if (dispatch.subjectVariable != null || site.owner.receiverTypeReference != null) return null
    val params = site.owner.valueParameters
    val write = params.size == 1
    if (params.size > 1) return null
    val wrapperCalls = site.wrappers
    val readerLambda = if (write) null else wrapperCalls.firstOrNull()?.lambdaArguments?.singleOrNull()?.getLambdaExpression()
    val subjectParameter = if (write) params.single() else readerLambda?.valueParameters?.singleOrNull()
    if (subject is KtNameReferenceExpression) {
        if (subjectParameter == null || subject.getReferencedName() != subjectParameter.name ||
            subject.mainReference.resolveToSymbol()?.psi != subjectParameter) return null
    } else {
        if (write) return null
        val directTag = when (subject) {
            is KtCallExpression -> subject
            is KtDotQualifiedExpression -> subject.selectorExpression as? KtCallExpression
            else -> null
        } ?: return null
        if (!consumesScalar(directTag)) return null
    }
    if (wrapperCalls.any { it.resolveToCall()?.singleFunctionCallOrNull() == null }) return null

    val cases = mutableMapOf<ClassId, KtNamedFunction>()
    val tags = mutableSetOf<Any>()
    val sentinels = mutableSetOf<ClassId>()
    var tagWrapper: KaNamedFunctionSymbol? = null
    for (entry in dispatch.entries) {
        if (entry.isElse) continue
        val condition = entry.conditions.singleOrNull() ?: return null
        val branch = entry.expression as? KtCallExpression ?: return null
        if (branch.calleeName() == null) return null
        val handler: KaNamedFunctionSymbol
        val subtype: ClassId
        val tag: KtExpression
        if (write) {
            tag = branch.valueArgumentList?.arguments?.singleOrNull()?.getArgumentExpression() ?: return null
            val lambda = branch.lambdaArguments.singleOrNull()?.getLambdaExpression() ?: return null
            val body = lambda.bodyExpression ?: return null
            if (condition is KtWhenConditionWithExpression) {
                if (body.statements.isNotEmpty()) return null
                val expression = condition.expression ?: return null
                val reference = when (expression) {
                    is KtNameReferenceExpression -> expression
                    is KtDotQualifiedExpression -> expression.selectorExpression as? KtNameReferenceExpression
                    else -> null
                } ?: return null
                val singleton = reference.mainReference.resolveToSymbol() as? KaNamedClassSymbol ?: return null
                val singletonId = singleton.classId ?: return null
                if (singleton.psi !is KtObjectDeclaration || singletonId in cases || !sentinels.add(singletonId)) return null
                val wrapper = function(branch) ?: return null
                if (tagWrapper != null && tagWrapper != wrapper) return null
                tagWrapper = wrapper
                if (!tags.add(tag.evaluate()?.value ?: return null)) return null
                continue
            }
            val pattern = condition as? KtWhenConditionIsPattern ?: return null
            if (pattern.isNegated || sentinels.isNotEmpty()) return null
            val patternType = pattern.typeReference ?: return null
            val delegate = singleStatement(body) as? KtCallExpression ?: return null
            if (delegate.calleeName() == null || delegate.lambdaArguments.isNotEmpty()) return null
            val operand = delegate.valueArguments.singleOrNull()?.getArgumentExpression() as? KtNameReferenceExpression ?: return null
            if (operand.getReferencedName() != subjectParameter?.name) return null
            subtype = fixedClass(patternType.type as? KaClassType) ?: return null
            if (operand.mainReference.resolveToSymbol()?.psi != subjectParameter) return null
            handler = localHandler(delegate, site.owner) ?: return null
            if (fixedClass(handler.valueParameters.singleOrNull()?.returnType as? KaClassType) != subtype) return null
            val wrapper = function(branch) ?: return null
            if (tagWrapper != null && tagWrapper != wrapper) return null
            tagWrapper = wrapper
        } else {
            tag = (condition as? KtWhenConditionWithExpression)?.expression ?: return null
            if (branch.valueArguments.isNotEmpty()) return null
            handler = localHandler(branch, site.owner) ?: return null
            if (handler.valueParameters.isNotEmpty()) return null
            subtype = fixedClass(handler.returnType as? KaClassType) ?: return null
        }
        val constant = tag.evaluate()?.value ?: return null
        if (!tags.add(constant)) return null
        val declaration = handler.psi as? KtNamedFunction ?: return null
        if (cases.put(subtype, declaration) != null) return null
    }
    return Dispatch(cases).takeIf { cases.size >= 2 }
}

fun payloadCall(expression: KtExpression): PayloadCall? {
    val cast = expression as? KtBinaryExpressionWithTypeRHS
    if (cast != null && cast.operationReference.getReferencedNameElementType() != KtTokens.AS_KEYWORD) return null
    val castType = if (cast == null) null else cast.right ?: return null
    return when (val operand = cast?.left ?: expression) {
        is KtCallExpression -> PayloadCall(operand, null, castType)
        is KtDotQualifiedExpression -> PayloadCall(
            operand.selectorExpression as? KtCallExpression ?: return null,
            operand.receiverExpression as? KtNameReferenceExpression ?: return null,
            castType,
        )
        else -> null
    }
}

fun KaSession.target(payload: PayloadCall, symbol: KaNamedFunctionSymbol): HandlerTarget? {
    val declaration = symbol.psi as? KtNamedFunction ?: return null
    if (symbol.modality != KaSymbolModality.FINAL || symbol.receiverParameter != null) return null
    val receiver = payload.receiver?.let {
        (it.mainReference.resolveToSymbol() as? KaValueParameterSymbol)?.psi as? KtParameter ?: return null
    }
    return HandlerTarget(declaration, receiver)
}

val mixedCodec = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val singleStatements = mutableMapOf<KtBlockExpression, KtExpression?>()
    val singleStatement: (KtBlockExpression) -> KtExpression? = { block ->
        if (block !in singleStatements) singleStatements[block] = block.statements.singleOrNull()
        singleStatements[block]
    }
    val sites = file.descendantsOfType<KtWhenExpression>().mapNotNull { dispatch ->
        if (dispatch.entries.size < 2 || dispatch.subjectExpression == null) return@mapNotNull null
        val site = dispatchSite(dispatch, singleStatement) ?: return@mapNotNull null
        dispatch to site
    }.toList()
    if (sites.isEmpty()) return@localInspection

    analyze(file) {
        val dispatches = sites.mapNotNull { (dispatch, site) ->
            summarize(dispatch, site, singleStatement)?.let { site.owner to it }
        }.toMap()
        if (dispatches.isEmpty()) return@analyze
        val dispatchNames = dispatches.keys.mapNotNull { it.name }.toSet()
        val handlerNames = dispatches.values.flatMap { dispatch -> dispatch.cases.values.mapNotNull { it.name } }.toSet()
        fun inspectCalls(calls: List<PayloadCall>, group: String, acceptsGroup: () -> Boolean) {
            val generic = calls.filter { it.call.calleeName() in dispatchNames }
            if (generic.isEmpty()) return
            val directCandidates = calls.filter { it.castType == null && it.call.calleeName() in handlerNames }
            if (directCandidates.isEmpty() || !acceptsGroup()) return
            val direct = directCandidates.mapNotNull { candidate ->
                function(candidate.call)?.let { target(candidate, it) }
            }.toSet()
            if (direct.isEmpty()) return
            for (payload in generic) {
                val (call, _, castType) = payload
                if (call.lambdaArguments.isNotEmpty()) continue
                if (castType != null && call.valueArguments.isNotEmpty()) continue
                val argument = if (castType == null) call.valueArguments.singleOrNull()?.getArgumentExpression() ?: continue else null
                val symbol = function(call) ?: continue
                val target = target(payload, symbol) ?: continue
                val summary = dispatches[target.declaration] ?: continue
                val type = if (castType != null && symbol.valueParameters.isEmpty()) {
                    castType.type
                } else if (argument != null && symbol.valueParameters.size == 1) {
                    argument.expressionType
                } else {
                    null
                }
                val subtype = fixedClass(type as? KaClassType) ?: continue
                val handler = summary.cases[subtype] ?: continue
                if (HandlerTarget(handler, target.receiver) !in direct) continue
                inspection.registerProblem(call, "This call uses tagged dispatch for a fixed subtype that another call in the same $group handles directly.")
            }
        }
        for (block in file.descendantsOfType<KtBlockExpression>()) {
            val calls = block.statements.mapNotNull { statement ->
                val expression = if (statement is KtProperty) statement.initializer ?: return@mapNotNull null else statement
                payloadCall(expression)
            }
            inspectCalls(calls, "block") { true }
        }
        for (call in file.descendantsOfType<KtCallExpression>()) {
            if (call.calleeName() == null) continue
            val arguments = call.valueArgumentList?.arguments ?: continue
            if (arguments.size < 2) continue
            val calls = arguments.mapNotNull { it.getArgumentExpression()?.let(::payloadCall) }
            inspectCalls(calls, "constructor argument list") { callSymbol(call) is KaConstructorSymbol }
        }
    }
}

listOf(
    InspectionKts(
        id = "mixed-tagged-codec-for-fixed-subtype",
        language = "kotlin",
        localTool = mixedCodec,
        name = "Mixed tagged and direct codec use for a fixed subtype",
        htmlDescription = """
            <html><body>
            <p>Reports a tagged dispatch call for a fixed subtype when another call in the same block or
            constructor argument list invokes the same subtype handler directly. Calls qualified by a
            parameter must use the same parameter. It recognizes a writer dispatching on the runtime type and
            supplying a tag to the branch wrapper, or a cast reader dispatching on a wrapper's tag parameter
            or the result of a recognized consuming scalar read.</p>
            <p>Review both sides of the codec before changing either call. Switching encodings can change the wire format.</p>
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
