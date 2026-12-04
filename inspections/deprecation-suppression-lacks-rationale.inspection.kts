import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiComment
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiWhiteSpace
import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotated
import org.jetbrains.kotlin.analysis.api.annotations.KaAnnotationValue
import org.jetbrains.kotlin.analysis.api.components.resolveToCall
import org.jetbrains.kotlin.analysis.api.components.type
import org.jetbrains.kotlin.analysis.api.resolution.singleFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaConstructorSymbol
import org.jetbrains.kotlin.analysis.api.symbols.containingDeclaration
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.psi.KtAnnotatedExpression
import org.jetbrains.kotlin.psi.KtAnnotation
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClassLiteralExpression
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtConstantExpression
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtDeclarationWithBody
import org.jetbrains.kotlin.psi.KtElement
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtFileAnnotationList
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtLiteralStringTemplateEntry
import org.jetbrains.kotlin.psi.KtModifierList
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtReturnExpression
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.kotlin.psi.KtSuperTypeCallEntry

val deprecationDiagnostics = setOf(
    "DEPRECATION",
    "DEPRECATION_ERROR",
    "DEPRECATION_ERROR_MIGRATION_PERIOD_WARNING",
    "OVERRIDE_DEPRECATION",
    "TYPEALIAS_EXPANSION_DEPRECATION",
    "TYPEALIAS_EXPANSION_DEPRECATION_ERROR",
    "VERSION_REQUIREMENT_DEPRECATION",
    "VERSION_REQUIREMENT_DEPRECATION_ERROR",
)
val deprecationAnnotationNames = setOf("kotlin.Deprecated", "java.lang.Deprecated")

fun isDeprecationDiagnostic(value: String): Boolean = value.uppercase() in deprecationDiagnostics

fun plainString(expression: PsiElement): String? {
    if (expression !is KtStringTemplateExpression) return null
    val entries = expression.entries
    return if (entries.all { it is KtLiteralStringTemplateEntry }) entries.joinToString("") { it.text } else null
}

fun isDeprecationArgument(value: KaAnnotationValue?): Boolean = when (value) {
    is KaAnnotationValue.ConstantValue -> (value.value.value as? String)?.let(::isDeprecationDiagnostic) == true
    is KaAnnotationValue.ArrayValue -> value.values.any(::isDeprecationArgument)
    else -> false
}

@OptIn(KaExperimentalApi::class)
fun isDeprecationSuppression(annotation: KtAnnotationEntry, candidates: List<KtExpression>): Boolean {
    val typeReference = annotation.typeReference ?: return false
    return analyze(annotation) {
        val type = typeReference.type as? KaClassType ?: return@analyze false
        type.classId.asSingleFqName().asString() == "kotlin.Suppress" && candidates.any { expression ->
            isDeprecationArgument(expression.evaluateAsAnnotationValue())
        }
    }
}

val trackerReference = Regex("""https?://[^\s]+|\b[A-Z][A-Z0-9]*-\d+\b|(?<!\w)#\d+""")
val word = Regex("""\p{L}[\p{L}'’-]*""")
val reasonCue = Regex(
    """\b(?:because|since|until|unless|otherwise|cannot|can't|must|needed|required|intentionally|deliberately|workaround|compatibility|conflicts? with|not (?:yet )?(?:available|supported)|no (?:public |stable |supported |direct )?(?:api|replacement|alternative)|to (?:avoid|keep|preserve|support|prevent|retain|allow|match|work around)|so (?:that|we|the))\b""",
    RegexOption.IGNORE_CASE,
)
val constraintCue = Regex(
    """\b(?:only (?:accept|understand|recognize|support|read|handle|work|run|provide|allow)s?|(?:do|does) not (?:accept|understand|recognize|support|read|handle)|(?:cannot|can't) (?:accept|understand|recognize|support|read|handle|open|parse|load|decode|run)|(?:older|legacy) (?:clients?|consumers?|hosts?|versions?) (?:reject|require|expect)s?)\b""",
    RegexOption.IGNORE_CASE,
)
val contextualCue = Regex(
    """\b(?:compatibility|deprecated|deprecation|suppression|no (?:public |stable |supported |direct )?(?:api|replacement|alternative))\b""",
    RegexOption.IGNORE_CASE,
)
val backReference = Regex(
    """\b(?:via|by|through|from) (?:this|that|the (?:previous|preceding|above|earlier)) (?:call|method|invocation|function|operation|api)\b""",
    RegexOption.IGNORE_CASE,
)
val explicitBackReference = Regex(
    """\b(?:(?:previous|preceding|above|earlier) (?:call|method|invocation|function|operation|api)|(?:call|method|invocation|function|operation) above)\b""",
    RegexOption.IGNORE_CASE,
)
val generatedFilePolicy = Regex(
    """\bgenerated\s+(?:files?|code|sources?)\s+(?:(?:should|may|can|must|normally|intentionally|always|typically|generally|explicitly)\s+){0,3}(?:ignore|suppress|disable)s?\s+(?:(?:all|the)\s+)?deprecation\b""",
    RegexOption.IGNORE_CASE,
)
val taskMarker = Regex("""^\s*(?:TODO|FIXME|XXX|HACK)\b[\s:—-]*""", RegexOption.IGNORE_CASE)
val cleanupAction = Regex(
    """^\s*(?:check|recheck|revisit|review|investigate|verify|consider|remove|clean\s*up|delete|drop|replace|migrate)\b""",
    RegexOption.IGNORE_CASE,
)
val explicitJustification = Regex("""\b(?:because|since|as long as|otherwise)\b""", RegexOption.IGNORE_CASE)

fun explainsSuppression(comment: PsiComment?, qualifier: Regex? = null, allowFilePolicy: Boolean = false): Boolean {
    if (comment == null) return false
    val prose = comment.text.lineSequence()
        .map { it.trim().trimStart('/', '*').trim() }
        .takeWhile { !it.startsWith("@") }
        .joinToString(" ")
        .replace(trackerReference, " ")
        .trim()
    if (prose.startsWith("Copyright", ignoreCase = true) || prose.startsWith("Licensed under", ignoreCase = true)) return false
    if (allowFilePolicy && generatedFilePolicy.containsMatchIn(prose)) return true
    val hasConstraint = constraintCue.containsMatchIn(prose)
    val withoutMarker = taskMarker.replaceFirst(prose, "")
    if (cleanupAction.containsMatchIn(withoutMarker) && !hasConstraint && !explicitJustification.containsMatchIn(prose)) return false
    return (hasConstraint || reasonCue.containsMatchIn(prose)) &&
            (qualifier == null || qualifier.containsMatchIn(prose)) && word.findAll(prose).take(3).count() == 3
}

fun adjacent(element: PsiElement, forward: Boolean, maxNewlines: Int): PsiElement? {
    val neighbor = if (forward) element.nextSibling else element.prevSibling
    if (neighbor !is PsiWhiteSpace) return neighbor
    if (neighbor.text.count { it == '\n' } > maxNewlines) return null
    return if (forward) neighbor.nextSibling else neighbor.prevSibling
}

fun hasPrecedingReason(element: PsiElement, qualifier: Regex? = null, allowFilePolicy: Boolean = false): Boolean {
    var current = adjacent(element, forward = false, maxNewlines = 1)
    while (current is PsiComment) {
        ProgressManager.checkCanceled()
        val precedingOnLine = adjacent(current, forward = false, maxNewlines = 0)
        if (precedingOnLine != null && precedingOnLine !is PsiComment) return false
        if (explainsSuppression(current, qualifier, allowFilePolicy)) return true
        current = adjacent(current, forward = false, maxNewlines = 1)
    }
    return false
}

fun hasAdjacentReason(element: PsiElement): Boolean =
    hasPrecedingReason(element) ||
            explainsSuppression(adjacent(element, forward = true, maxNewlines = 0) as? PsiComment)

fun directCall(expression: KtExpression?): KtCallExpression? =
    (if (expression is KtQualifiedExpression) expression.selectorExpression else expression) as? KtCallExpression

fun KaAnnotated.hasKnownDeprecation(): Boolean =
    annotations.any { it.classId?.asSingleFqName()?.asString() in deprecationAnnotationNames }

@OptIn(KaExperimentalApi::class)
fun hasDirectDeprecation(call: KtElement): Boolean? = analyze(call) {
    val symbol = call.resolveToCall()?.singleFunctionCallOrNull()?.symbol ?: return@analyze null
    if (symbol.hasKnownDeprecation()) return@analyze true
    if (symbol is KaConstructorSymbol) {
        val owner = symbol.containingDeclaration ?: return@analyze null
        return@analyze owner.hasKnownDeprecation()
    }
    false
}

fun hasLeadingBodyReasonOrUnknownTarget(block: KtBlockExpression?): Boolean {
    val leftBrace = block?.lBrace ?: return false
    var current = adjacent(leftBrace, forward = true, maxNewlines = 1)
    var hasConstraint = false
    while (current is PsiComment) {
        ProgressManager.checkCanceled()
        if (explainsSuppression(current, contextualCue)) return true
        if (!hasConstraint) hasConstraint = explainsSuppression(current, constraintCue)
        current = adjacent(current, forward = true, maxNewlines = 1)
    }
    if (!hasConstraint) return false
    val statement = current as? KtExpression
    val call = directCall(if (statement is KtReturnExpression) statement.returnedExpression else statement) ?: return false
    return hasDirectDeprecation(call) != false
}

fun hasSuperConstructorReasonOrUnknownTarget(owner: KtClassOrObject): Boolean {
    for (entry in owner.superTypeListEntries) {
        ProgressManager.checkCanceled()
        if (entry is KtSuperTypeCallEntry &&
            entry.valueArguments.any { hasPrecedingReason(it.asElement(), contextualCue) } &&
            hasDirectDeprecation(entry) != false
        ) return true
    }
    return false
}

fun hasFollowingCallReason(owner: KtAnnotatedExpression): Boolean {
    if (owner.parent !is KtBlockExpression) return false
    if (directCall(owner.baseExpression) == null) return false
    val comment = adjacent(owner, forward = true, maxNewlines = 2) as? PsiComment
    if (comment == null) return false
    if (adjacent(owner, forward = true, maxNewlines = 0) == comment) return explainsSuppression(comment)
    if (explainsSuppression(comment, explicitBackReference)) return true
    val next = adjacent(comment, forward = true, maxNewlines = 1) as? KtExpression
    return directCall(next) == null && explainsSuppression(comment, backReference)
}

fun hasScopeReasonOrUnknownTarget(owner: PsiElement): Boolean {
    val declaration = owner as? KtDeclaration
    if (explainsSuppression(declaration?.docComment) || hasPrecedingReason(owner, allowFilePolicy = owner is KtFileAnnotationList)) return true
    if (declaration?.modifierList?.let { hasPrecedingReason(it) } == true) return true
    if (owner is KtClassOrObject && hasSuperConstructorReasonOrUnknownTarget(owner)) return true
    if (owner is KtAnnotatedExpression && hasFollowingCallReason(owner)) return true
    val body = when (owner) {
        is KtDeclarationWithBody -> owner.bodyExpression
        is KtAnnotatedExpression -> owner.baseExpression
        else -> null
    }
    return hasLeadingBodyReasonOrUnknownTarget(body as? KtBlockExpression) ||
            hasLeadingBodyReasonOrUnknownTarget((body as? KtIfExpression)?.then as? KtBlockExpression)
}

val tool = localInspection { file, inspection ->
    if (file !is KtFile) return@localInspection
    val scopeReasons = mutableMapOf<PsiElement, Boolean>()
    val groupReasons = mutableMapOf<KtAnnotation, Boolean>()
    for (annotation in file.descendantsOfType<KtAnnotationEntry>()) {
        ProgressManager.checkCanceled()
        val candidates = annotation.valueArguments.mapNotNull { it.getArgumentExpression() }.filter { expression ->
            expression !is KtConstantExpression && expression !is KtClassLiteralExpression &&
                    plainString(expression)?.let(::isDeprecationDiagnostic) != false
        }
        if (candidates.isEmpty() || hasAdjacentReason(annotation)) continue
        val group = annotation.parent as? KtAnnotation
        if (group != null && groupReasons.getOrPut(group) { hasAdjacentReason(group) }) continue
        val container = (group ?: annotation).parent
        val owner = when (container) {
            is KtModifierList -> container.parent
            is KtFileAnnotationList -> container
            else -> container
        }
        if (owner != null && scopeReasons.getOrPut(owner) { hasScopeReasonOrUnknownTarget(owner) }) continue
        if (!isDeprecationSuppression(annotation, candidates)) continue
        inspection.registerProblem(annotation, "Explain why this deprecation suppression is needed, or remove it if it is obsolete")
    }
}

listOf(
    InspectionKts(
        id = "deprecation-suppression-lacks-rationale",
        name = "Deprecation suppression without a nearby explanation",
        language = "kotlin",
        localTool = tool,
        level = HighlightDisplayLevel.WARNING,
        htmlDescription = """
            <html><body>
            Reports Kotlin <code>@Suppress</code> annotations for deprecation diagnostics when no nearby comment
            appears to explain why the suppression is needed. A bare issue reference or a reminder to clean up later
            does not explain the need for the suppression. Explain why it is still needed, or remove it if it is obsolete.
            This inspection does not determine whether the suppressed diagnostic would still occur.
            </body></html>
        """.trimIndent(),
    ),
)
