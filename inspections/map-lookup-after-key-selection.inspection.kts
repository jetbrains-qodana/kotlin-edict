import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiElement
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.KaImplicitReceiverValue
import org.jetbrains.kotlin.analysis.api.resolution.successfulFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.successfulVariableAccessCall
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaCallableSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaValueParameterSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaVariableSymbol
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.*

val mapOwners = setOf(
    "kotlin.collections.Map", "kotlin.collections.MutableMap", "kotlin.collections.AbstractMap",
    "kotlin.collections.HashMap", "kotlin.collections.LinkedHashMap",
    "java.util.Map", "java.util.AbstractMap", "java.util.HashMap", "java.util.LinkedHashMap",
    "java.util.SortedMap", "java.util.NavigableMap", "java.util.TreeMap",
)
val keySelectors = setOf("first", "firstOrNull", "find", "last", "lastOrNull", "findLast", "single", "singleOrNull")

fun KtExpression?.unwrapped(): KtExpression? = KtPsiUtil.deparenthesize(this)

fun KtExpression?.reference(): KtNameReferenceExpression? = unwrapped() as? KtNameReferenceExpression

fun KtCallExpression.calleeName(): String? = calleeExpression.reference()?.getReferencedName()

fun KaSession.function(expression: KtExpression): KaCallableSymbol? =
    expression.resolveToCall()?.successfulFunctionCallOrNull()?.symbol

fun KaCallableSymbol.isMapMember(name: String): Boolean {
    val id = callableId ?: return false
    return id.callableName.asString() == name && id.classId?.asSingleFqName()?.asString() in mapOwners
}

fun KaCallableSymbol.isCollectionFunction(name: String): Boolean =
    callableId?.asSingleFqName()?.asString() == "kotlin.collections.$name"

data class StableBinding(val variable: KaVariableSymbol, val receiver: KaSymbol? = null)

fun KaSession.stableBinding(reference: KtNameReferenceExpression): StableBinding? {
    val symbol = reference.mainReference.resolveToSymbol() as? KaVariableSymbol ?: return null
    when (val declaration = symbol.psi) {
        is KtProperty -> {
            if (declaration.isVar || declaration.hasDelegate()) return null
            if (declaration.isLocal) return StableBinding(symbol)
            if (declaration.parent !is KtClassBody || !declaration.hasModifier(KtTokens.PRIVATE_KEYWORD) ||
                declaration.receiverTypeReference != null || declaration.getter != null
            ) return null
        }
        is KtParameter -> {
            if (!declaration.hasValOrVar()) return StableBinding(symbol)
            if (declaration.valOrVarKeyword?.node?.elementType != KtTokens.VAL_KEYWORD ||
                !declaration.hasModifier(KtTokens.PRIVATE_KEYWORD)
            ) return null
        }
        else -> return null
    }
    val call = reference.resolveToCall()?.successfulVariableAccessCall() ?: return null
    if (call.symbol != symbol) return null
    val receiver = call.dispatchReceiver as? KaImplicitReceiverValue ?: return null
    return StableBinding(symbol, receiver.symbol)
}

fun KaSession.keyView(expression: KtExpression?): KtExpression? {
    val access = expression.unwrapped() as? KtDotQualifiedExpression ?: return null
    val property = access.selectorExpression.reference() ?: return null
    if (property.getReferencedName() != "keys") return null
    val symbol = property.mainReference.resolveToSymbol() as? KaCallableSymbol ?: return null
    return access.receiverExpression.takeIf { symbol.isMapMember("keys") || symbol.isMapMember("keySet") }
}

data class Lookup(val expression: KtExpression, val map: KtNameReferenceExpression, val key: KtExpression)

fun lookupShape(expression: KtExpression): Lookup? {
    val receiver: KtExpression
    val argument: KtExpression?
    when (expression) {
        is KtArrayAccessExpression -> {
            receiver = expression.arrayExpression ?: return null
            argument = expression.indexExpressions.singleOrNull()
            var outer: PsiElement = expression
            while (outer.parent is KtParenthesizedExpression) outer = outer.parent
            when (val parent = outer.parent) {
                is KtBinaryExpression -> if (parent.left == outer && parent.operationToken in KtTokens.ALL_ASSIGNMENTS) return null
                is KtUnaryExpression -> if (parent.operationToken == KtTokens.PLUSPLUS || parent.operationToken == KtTokens.MINUSMINUS) return null
            }
        }
        is KtDotQualifiedExpression -> {
            val call = expression.selectorExpression as? KtCallExpression ?: return null
            val name = call.calleeName()
            if (name != "get" && name != "getValue") return null
            receiver = expression.receiverExpression
            argument = call.valueArguments.singleOrNull()?.getArgumentExpression()
        }
        else -> return null
    }
    val key = argument.unwrapped() ?: return null
    if (key !is KtNameReferenceExpression && key !is KtDotQualifiedExpression) return null
    return Lookup(expression, receiver.reference() ?: return null, key)
}

fun KaSession.isMapLookup(expression: KtExpression): Boolean {
    return when (expression) {
        is KtArrayAccessExpression -> function(expression)?.isMapMember("get") == true
        is KtDotQualifiedExpression -> {
            val call = expression.selectorExpression as? KtCallExpression ?: return false
            val symbol = function(call) ?: return false
            symbol.isMapMember("get") || symbol.isCollectionFunction("getValue")
        }
        else -> false
    }
}

fun KaSession.filteredKeyView(expression: KtExpression?): StableBinding? {
    val filter = expression.unwrapped() as? KtDotQualifiedExpression ?: return null
    val call = filter.selectorExpression as? KtCallExpression ?: return null
    if (call.calleeName() != "filter") return null
    val predicate = call.valueArguments.singleOrNull()?.getArgumentExpression().unwrapped() as? KtLambdaExpression ?: return null
    val body = predicate.bodyExpression?.statements?.singleOrNull().unwrapped() ?: return null
    val key: KtNameReferenceExpression
    val map: KtNameReferenceExpression
    val membership: KtExpression
    when (body) {
        is KtBinaryExpression -> {
            if (body.operationToken != KtTokens.IN_KEYWORD) return null
            key = body.left.reference() ?: return null
            map = body.right.reference() ?: return null
            membership = body
        }
        is KtDotQualifiedExpression -> {
            val contains = body.selectorExpression as? KtCallExpression ?: return null
            if (contains.calleeName() != "containsKey") return null
            key = contains.valueArguments.singleOrNull()?.getArgumentExpression().reference() ?: return null
            map = body.receiverExpression.reference() ?: return null
            membership = contains
        }
        else -> return null
    }
    if (keyView(filter.receiverExpression) == null || function(call)?.isCollectionFunction("filter") != true) return null
    val keySymbol = key.mainReference.resolveToSymbol() as? KaValueParameterSymbol ?: return null
    if (keySymbol.containingSymbol?.psi != predicate.functionLiteral) return null
    val contains = function(membership) ?: return null
    val isMapMembership = if (membership is KtCallExpression) contains.isMapMember("containsKey") else contains.isCollectionFunction("contains")
    if (!isMapMembership) return null
    return stableBinding(map)
}

fun KaSession.loopMap(expression: KtExpression?): StableBinding? =
    keyView(expression).reference()?.let { stableBinding(it) } ?: filteredKeyView(expression)

fun KaSession.selectedKeyMap(selection: KtExpression?): StableBinding? {
    val qualified = selection.unwrapped() as? KtDotQualifiedExpression ?: return null
    val call = qualified.selectorExpression as? KtCallExpression ?: return null
    val callee = call.calleeName() ?: return null
    if (callee !in keySelectors) return null
    val map = keyView(qualified.receiverExpression).reference() ?: return null
    if (function(call)?.isCollectionFunction(callee) != true) return null
    return stableBinding(map)
}

fun KtProperty.keySelection(): KtExpression? {
    if (!isLocal || isVar || hasDelegate()) return null
    val value = initializer.unwrapped()
    return if (value is KtBinaryExpression && value.operationToken == KtTokens.ELVIS &&
        value.right.unwrapped() is KtReturnExpression
    ) value.left else value
}

fun KtExpression.isReturnGuard(): Boolean {
    val guard = unwrapped() as? KtIfExpression ?: return false
    if (guard.`else` != null) return false
    val branch = guard.then.unwrapped()
    val exit = (if (branch is KtBlockExpression) branch.statements.singleOrNull().unwrapped() else branch)
        as? KtReturnExpression ?: return false
    return exit.getTargetLabel() == null
}

fun <Key, Value> MutableMap<Key, Value?>.cached(key: Key, compute: () -> Value?): Value? {
    if (key !in this) this[key] = compute()
    return this[key]
}

val mapLookupAfterKeySelection = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    analyze(file) {
        val sources = mutableMapOf<KtElement, StableBinding?>()
        val keyViews = mutableMapOf<KtProperty, StableBinding?>()
        val scopeEntries = mutableMapOf<KtExpression, KtElement>()
        val activeSources = mutableSetOf<KtElement>()
        val forEachCalls = mutableMapOf<KtFunctionLiteral, KtDotQualifiedExpression>()

        fun iterationSource(expression: KtExpression?): StableBinding? {
            val range = expression.unwrapped() ?: return null
            if (range !is KtNameReferenceExpression) return loopMap(range)
            val declaration = stableBinding(range)?.variable?.psi as? KtProperty ?: return null
            if (declaration.containingFile != file || !declaration.isLocal) return null
            return keyViews.cached(declaration) { loopMap(declaration.initializer) }
        }

        fun forEachKeyMap(keySymbol: KaSymbol): StableBinding? {
            val parameter = keySymbol as? KaValueParameterSymbol ?: return null
            val literal = parameter.containingSymbol?.psi as? KtFunctionLiteral ?: return null
            if (literal !in activeSources) return null
            val receiverCall = forEachCalls[literal] ?: return null
            return sources.cached(literal) {
                val call = receiverCall.selectorExpression as? KtCallExpression ?: return@cached null
                if (function(call)?.isCollectionFunction("forEach") != true) return@cached null
                iterationSource(receiverCall.receiverExpression)
            }
        }

        fun referencedKeyMap(reference: KtNameReferenceExpression): StableBinding? {
            if (activeSources.isEmpty()) return null
            val keySymbol = reference.mainReference.resolveToSymbol() ?: return null
            val key = keySymbol.psi
            if (key != null && key.containingFile != file) return null
            return when (key) {
                is KtParameter -> {
                    val loop = key.parent as? KtForExpression
                    if (loop != null) {
                        if (loop !in activeSources || loop.loopParameter != key) return null
                        return sources.cached(loop) { iterationSource(loop.loopRange) }
                    }
                    forEachKeyMap(keySymbol)
                }
                is KtProperty -> {
                    if (key !in activeSources) return null
                    sources.cached(key) { selectedKeyMap(key.keySelection()) }
                }
                else -> forEachKeyMap(keySymbol)
            }
        }

        fun consider(lookup: Lookup) {
            val sourceMap = when (val key = lookup.key) {
                is KtNameReferenceExpression -> referencedKeyMap(key)
                else -> selectedKeyMap(key)
            } ?: return
            if (stableBinding(lookup.map) != sourceMap || !isMapLookup(lookup.expression)) return
            inspection.registerProblem(lookup.expression, "Map value is looked up after selecting its key; consider using the map entry")
        }

        file.accept(object : KtTreeVisitorVoid() {
            override fun visitElement(element: PsiElement) {
                ProgressManager.checkCanceled()
                when (element) {
                    is KtForExpression -> element.body?.let { scopeEntries[it] = element }
                    is KtDotQualifiedExpression -> {
                        val call = element.selectorExpression as? KtCallExpression
                        if (call?.calleeName() == "forEach") {
                            val lambda = call.valueArguments.singleOrNull()?.getArgumentExpression().unwrapped() as? KtLambdaExpression
                            if (lambda != null) {
                                val literal = lambda.functionLiteral
                                scopeEntries[lambda] = literal
                                forEachCalls[literal] = element
                            }
                        }
                    }
                    is KtBlockExpression -> {
                        var previous: KtProperty? = null
                        for (statement in element.statements) {
                            ProgressManager.checkCanceled()
                            previous?.let { scopeEntries[statement] = it }
                            if (previous == null || !statement.isReturnGuard()) previous = statement as? KtProperty
                        }
                    }
                }
                val entered = if (element is KtExpression) scopeEntries.remove(element) else null
                if (entered != null) activeSources.add(entered)
                try {
                    if (element is KtExpression) lookupShape(element)?.let { consider(it) }
                    super.visitElement(element)
                } finally {
                    if (entered != null) activeSources.remove(entered)
                }
            }
        })
    }
}

listOf(
    InspectionKts(
        id = "map-lookup-after-key-selection",
        language = "kotlin",
        localTool = mapLookupAfterKeySelection,
        name = "Map lookup after key selection",
        htmlDescription = """
            <p>Reports a map value lookup by a key selected from that map's keys or obtained by iterating that
            map's keys or a key view filtered to keys present in that map.</p>
            <p>Consider selecting or iterating map entries to read their keys and values together. Preserve the
            intended key order, filtering, missing-key handling, and any map updates when changing the code.</p>
        """.trimIndent(),
        level = HighlightDisplayLevel.WEAK_WARNING,
    ),
)
