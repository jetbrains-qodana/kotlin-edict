import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiErrorElement
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotationValue
import org.jetbrains.kotlin.analysis.api.components.*
import org.jetbrains.kotlin.analysis.api.resolution.singleFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.*
import org.jetbrains.kotlin.analysis.api.types.*
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.psi.*

private val optInId = ClassId.topLevel(FqName("kotlin.OptIn"))
private val requiresOptInId = ClassId.topLevel(FqName("kotlin.RequiresOptIn"))
private val subclassOptInId = ClassId.topLevel(FqName("kotlin.SubclassOptInRequired"))

private class ScopeUses {
    val markers = mutableSetOf<ClassId>()
    var unknown = false
    var hasIndependentCallback = false
    var useCount = 0
    var callbackUseCount = 0
}

private class UsageFacts(
    private val session: KaSession,
    private val fileMarkers: Set<ClassId>,
) {
    private val annotationsBySymbol = mutableMapOf<KaDeclarationSymbol, Set<ClassId>?>()
    private val signaturesBySymbol = mutableMapOf<KaCallableSymbol, Set<ClassId>?>()
    private val overrideRisks = mutableMapOf<KaCallableSymbol, Boolean>()
    private val subclassMarkersBySymbol = mutableMapOf<KaClassLikeSymbol, Set<ClassId>?>()

    fun annotationId(entry: KtAnnotationEntry): ClassId? = with(session) {
        (entry.typeReference?.type?.expandedSymbol as? KaNamedClassSymbol)?.classId
    }

    fun optInMarkers(entry: KtAnnotationEntry): Set<ClassId>? = with(session) {
        val result = mutableSetOf<ClassId>()
        for (argument in entry.valueArguments) {
            val literal = argument.getArgumentExpression() as? KtClassLiteralExpression ?: return null
            val type = literal.expressionType as? KaClassType ?: return null
            val marker = type.typeArguments.singleOrNull()?.type?.expandedSymbol as? KaNamedClassSymbol ?: return null
            if (requiresOptInId !in marker.annotations) return null
            result.add(marker.classId ?: return null)
        }
        return result
    }

    private fun declarationMarkers(symbol: KaDeclarationSymbol): Set<ClassId>? = with(session) {
        if (symbol in annotationsBySymbol) return annotationsBySymbol[symbol]
        val result = mutableSetOf<ClassId>()
        for (annotation in symbol.annotations) {
            val id = annotation.classId
            if (id == null) {
                annotationsBySymbol[symbol] = null
                return null
            }
            if (id in fileMarkers && result.add(id) && result.size > 1) {
                annotationsBySymbol[symbol] = null
                return null
            }
        }
        val owner = symbol.containingDeclaration as? KaClassSymbol
        if (owner != null) {
            val inherited = declarationMarkers(owner)
            if (inherited == null) {
                annotationsBySymbol[symbol] = null
                return null
            }
            if (result.isEmpty()) {
                annotationsBySymbol[symbol] = inherited
                return inherited
            }
            if (inherited.isNotEmpty() && inherited != result) {
                annotationsBySymbol[symbol] = null
                return null
            }
        }
        annotationsBySymbol[symbol] = result
        return result
    }

    private fun collectType(type: KaType, result: MutableSet<ClassId>): Boolean = with(session) {
        ProgressManager.checkCanceled()
        if (type is KaErrorType) return false
        if (type is KaClassType) {
            val classifier = type.expandedSymbol ?: return false
            result.addAll(declarationMarkers(classifier) ?: return false)
            for (argument in type.typeArguments) {
                val argumentType = argument.type ?: continue
                if (!collectType(argumentType, result)) return false
            }
        }
        true
    }

    private fun signatureMarkers(symbol: KaCallableSymbol): Set<ClassId>? {
        if (symbol !in signaturesBySymbol) {
            val types = sequence {
                yield(symbol.returnType)
                symbol.receiverParameter?.let { yield(it.returnType) }
                if (symbol is KaFunctionSymbol) {
                    for (parameter in symbol.valueParameters) yield(parameter.returnType)
                }
            }
            val result = mutableSetOf<ClassId>()
            signaturesBySymbol[symbol] = result.takeIf { types.all { type -> collectType(type, result) } }
        }
        return signaturesBySymbol[symbol]
    }

    fun requirements(symbol: KaDeclarationSymbol): Pair<Set<ClassId>, Set<ClassId>>? {
        val direct = declarationMarkers(symbol) ?: return null
        val signature = if (symbol is KaCallableSymbol) signatureMarkers(symbol) ?: return null else emptySet()
        return direct to signature
    }

    private fun riskyOverride(symbol: KaCallableSymbol): Boolean = with(session) {
        ProgressManager.checkCanceled()
        overrideRisks.getOrPut(symbol) {
            val own = requirements(symbol)
            own == null || own.first.isNotEmpty() || own.second.isNotEmpty() ||
                symbol.directlyOverriddenSymbols.any(::riskyOverride)
        }
    }

    fun canNarrowOverride(function: KtNamedFunction): Boolean = with(session) {
        if (!function.hasModifier(KtTokens.OVERRIDE_KEYWORD)) return true
        val symbol = function.symbol
        val own = signatureMarkers(symbol)
        val overridden = symbol.directlyOverriddenSymbols.iterator()
        if (own == null || own.isNotEmpty() || !overridden.hasNext()) return false
        while (overridden.hasNext()) if (riskyOverride(overridden.next())) return false
        true
    }

    private fun subclassMarkers(symbol: KaClassLikeSymbol): Set<ClassId>? {
        if (symbol !in subclassMarkersBySymbol) {
            val annotations = symbol.annotations
            subclassMarkersBySymbol[symbol] = if (annotations.any { it.classId == null }) null else {
                val subclassAnnotations = annotations.filter { it.classId == subclassOptInId }
                if (subclassAnnotations.isEmpty()) emptySet() else {
                    val argument = subclassAnnotations.singleOrNull()?.arguments?.singleOrNull()?.expression
                    val marker = (argument as? KaAnnotationValue.ClassLiteralValue)?.classId
                    marker?.let(::setOf)
                }
            }
        }
        return subclassMarkersBySymbol[symbol]
    }

    fun canNarrowClass(declaration: KtClassOrObject, marker: ClassId): Boolean = with(session) {
        declaration.superTypeListEntries.all { supertype ->
            ProgressManager.checkCanceled()
            val classifier = supertype.typeReference?.type?.expandedSymbol ?: return@all false
            val requirements = subclassMarkers(classifier) ?: return@all false
            marker !in requirements
        }
    }
}

private class UsageScanner(
    private val session: KaSession,
    private val facts: UsageFacts,
    private val markers: Set<ClassId>,
    private val ownOptIn: KtAnnotationEntry,
) {
    private val shielded = mutableSetOf<ClassId>()

    private fun collectSymbol(symbol: KaSymbol, uses: ScopeUses) {
        if (symbol !is KaDeclarationSymbol) return
        val required = facts.requirements(symbol)
        if (required == null) {
            uses.unknown = true
            return
        }
        record(required.first, uses)
        record(required.second, uses)
    }

    private fun record(required: Set<ClassId>, uses: ScopeUses) {
        val smaller = if (required.size < markers.size) required else markers
        val larger = if (smaller === required) markers else required
        for (marker in smaller) {
            if (marker in larger && marker !in shielded) {
                uses.markers.add(marker)
                uses.useCount++
            }
        }
    }

    fun scan(element: PsiElement, uses: ScopeUses, inCallback: Boolean = false) {
        ProgressManager.checkCanceled()
        if (uses.unknown || shielded.size == markers.size || element == ownOptIn) return
        val useCountBefore = uses.useCount
        val callback = !inCallback && element is KtLambdaExpression
        val annotations = (element as? KtAnnotated)?.annotationEntries.orEmpty()
        val addedShields = if (annotations.isNotEmpty()) mutableListOf<ClassId>() else null
        for (entry in annotations) {
            val id = facts.annotationId(entry)
            when {
                id == null -> uses.unknown = true
                id == optInId -> {
                    val acknowledged = facts.optInMarkers(entry)
                    if (acknowledged == null || entry.useSiteTarget != null) {
                        uses.unknown = true
                    } else {
                        for (marker in acknowledged) {
                            if (marker in markers && shielded.add(marker)) addedShields?.add(marker)
                        }
                    }
                }
                id in markers && entry.useSiteTarget == null -> {
                    if (shielded.add(id)) addedShields?.add(id)
                }
            }
        }
        try {
            if (uses.unknown || shielded.size == markers.size) return
            when (element) {
                is PsiErrorElement -> uses.unknown = true
                is KtAnnotationEntry -> when (facts.annotationId(element)) {
                    null -> uses.unknown = true
                    optInId -> {
                        if (facts.optInMarkers(element) == null) uses.unknown = true
                        return
                    }
                }
                is KtArrayAccessExpression -> with(session) {
                    val symbol = element.resolveToCall()?.singleFunctionCallOrNull()?.symbol
                    if (symbol == null) uses.unknown = true else collectSymbol(symbol, uses)
                }
                is KtNameReferenceExpression, is KtOperationReferenceExpression -> with(session) {
                    val reference = element as KtSimpleNameExpression
                    if (reference.parent is KtValueArgumentName || reference.parent is KtLabelReferenceExpression) return@with
                    if (reference is KtOperationReferenceExpression && reference.getReferencedName() in nonCallOperators) return@with
                    val symbol = reference.mainReference.resolveToSymbol()
                    if (symbol == null) uses.unknown = true else collectSymbol(symbol, uses)
                }
            }
            var child = element.firstChild
            while (child != null && !uses.unknown) {
                scan(child, uses, inCallback || callback)
                child = child.nextSibling
            }
            if (callback && !uses.unknown) {
                val callbackUses = uses.useCount - useCountBefore
                uses.callbackUseCount += callbackUses
                if (callbackUses == 0 && (element as KtLambdaExpression).bodyExpression?.statements?.isNotEmpty() == true) {
                    uses.hasIndependentCallback = true
                }
            }
        } finally {
            if (addedShields != null) for (marker in addedShields) shielded.remove(marker)
        }
    }

    private val nonCallOperators = setOf("=", "===", "!==", "&&", "||", "?:", "!!", "as", "as?", "is", "!is")
}

private fun KtDeclaration.canNarrow(): Boolean = when (this) {
    is KtNamedFunction -> bodyExpression != null
    is KtClassOrObject -> body != null
    else -> false
}

val scopeInspection = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val names = mutableSetOf("OptIn")
    for (import in file.importDirectives) {
        if (import.importedFqName == optInId.asSingleFqName()) import.aliasName?.let(names::add)
    }
    var hasCandidate = false
    file.accept(object : KtTreeVisitorVoid() {
        override fun visitDeclaration(declaration: KtDeclaration) {
            ProgressManager.checkCanceled()
            if (hasCandidate) return
            if (declaration.canNarrow() && declaration.annotationEntries.any { it.shortName?.asString() in names }) {
                hasCandidate = true
            } else {
                super.visitDeclaration(declaration)
            }
        }
    })
    if (!hasCandidate) return@localInspection

    analyze(file) {
        val annotationReader = UsageFacts(this, emptySet())
        val enclosingMarkers = mutableMapOf<ClassId, Int>()
        for (entry in file.fileAnnotationList?.annotationEntries.orEmpty()) {
            ProgressManager.checkCanceled()
            if (entry.shortName?.asString() !in names) continue
            val id = annotationReader.annotationId(entry) ?: return@analyze
            if (id == optInId) {
                val markers = annotationReader.optInMarkers(entry) ?: return@analyze
                for (marker in markers) enclosingMarkers[marker] = 1
            }
        }
        val parsed = mutableListOf<Triple<KtDeclaration, KtAnnotationEntry, Set<ClassId>>>()
        file.accept(object : KtTreeVisitorVoid() {
            private var insideCandidateClass = false

            override fun visitDeclaration(declaration: KtDeclaration) {
                ProgressManager.checkCanceled()
                val entries = buildList {
                    for (entry in declaration.annotationEntries) {
                        if (entry.shortName?.asString() !in names) continue
                        val id = annotationReader.annotationId(entry) ?: return
                        if (id == optInId) {
                            if (entry.useSiteTarget != null) return
                            add(entry)
                        }
                    }
                }
                if (entries.isEmpty()) {
                    super.visitDeclaration(declaration)
                    return
                }

                val scopes = entries.map { annotationReader.optInMarkers(it) ?: return }
                val markers = scopes.singleOrNull()
                val marker = markers?.singleOrNull()
                val candidate = marker != null && marker !in enclosingMarkers && declaration.canNarrow() &&
                    !(declaration is KtClassOrObject && insideCandidateClass) && declaration.annotationEntries.none {
                        if (it == entries.single()) false else {
                            val id = annotationReader.annotationId(it)
                            id == null || id == marker
                        }
                    }
                if (candidate) {
                    parsed.add(Triple(declaration, entries.single(), checkNotNull(markers)))
                    if (declaration is KtNamedFunction) return
                }

                val previousCandidateClass = insideCandidateClass
                if (candidate && declaration is KtClassOrObject) insideCandidateClass = true
                for (scope in scopes) for (scoped in scope) enclosingMarkers.merge(scoped, 1, Int::plus)
                try {
                    super.visitDeclaration(declaration)
                } finally {
                    for (scope in scopes) for (scoped in scope) {
                        enclosingMarkers.computeIfPresent(scoped) { _, count -> (count - 1).takeIf { it != 0 } }
                    }
                    insideCandidateClass = previousCandidateClass
                }
            }
        })
        val facts = UsageFacts(this, parsed.flatMapTo(mutableSetOf()) { it.third })
        for ((declaration, entry, markers) in parsed) {
            ProgressManager.checkCanceled()
            if (declaration is KtNamedFunction && !facts.canNarrowOverride(declaration)) continue
            if (declaration is KtClassOrObject && !facts.canNarrowClass(declaration, markers.single())) continue
            val scanner = UsageScanner(this, facts, markers, entry)

            val body = when (declaration) {
                is KtNamedFunction -> declaration.bodyExpression
                is KtClassOrObject -> declaration.body
                else -> null
            } ?: continue
            val header = ScopeUses()
            var child = declaration.firstChild
            while (child != null && !header.unknown) {
                if (child != body) scanner.scan(child, header)
                child = child.nextSibling
            }
            if (header.unknown || header.markers.isNotEmpty()) continue

            val regions = when (body) {
                is KtBlockExpression -> body.statements
                is KtClassBody -> body.declarations
                else -> listOf(body)
            }
            var hasIndependentRegion = false
            var unknown = false
            val bodyMarkers = mutableSetOf<ClassId>()
            for (region in regions) {
                val uses = ScopeUses()
                scanner.scan(region, uses)
                if (uses.unknown) {
                    unknown = true
                    break
                }
                val callbackOnlyUses = uses.hasIndependentCallback && uses.callbackUseCount > 0 &&
                    uses.callbackUseCount == uses.useCount
                if (uses.markers.isEmpty() || declaration is KtNamedFunction && callbackOnlyUses) {
                    hasIndependentRegion = true
                }
                bodyMarkers.addAll(uses.markers)
            }
            val expressionBody = declaration is KtNamedFunction && !declaration.hasBlockBody()
            if (!unknown && (expressionBody || hasIndependentRegion) && bodyMarkers.size == markers.size) {
                inspection.registerProblem(entry, "Consider scoping this opt-in to the code that uses the opted-in APIs")
            }
        }
    }
}

listOf(
    InspectionKts(
        id = "opt-in-scoped-to-declaration-that-needs-it",
        language = "kotlin",
        name = "Declaration-wide opt-in with localized uses",
        htmlDescription = """
            <html><body>
            Reports single-marker <code>@OptIn</code> on functions and classes when resolved uses of the marker
            are in the body, not in the declaration header, and are limited to an expression body or a
            subset of statements, callback bodies, or class members. Consider acknowledging the opt-in closer to those uses.
            </body></html>
        """.trimIndent(),
        localTool = scopeInspection,
        level = HighlightDisplayLevel.WEAK_WARNING,
    ),
)
