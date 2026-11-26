import com.intellij.psi.PsiElement
import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtIfExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtParenthesizedExpression
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtWhenExpression

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
    Reports getter-versus-setter selection when the choice is derived from a String name-prefix test.
    Inferring which accessor represents a requested declaration from its name convention is fragile;
    match the requested declaration or signature against the accessor candidates instead.
    </body>
    </html>
""".trimIndent()

fun unparenthesized(expression: KtExpression?): KtExpression? =
    if (expression is KtParenthesizedExpression) unparenthesized(expression.expression) else expression

data class PrefixTest(val reportElement: PsiElement)

fun resolvedStringPrefixTest(expression: KtExpression?): PrefixTest? {
    val unwrapped = unparenthesized(expression)
    val (candidate, reportElement) = if (unwrapped is KtNameReferenceExpression) {
        val property = unwrapped.reference?.resolve() as? KtProperty ?: return null
        if (property.containingFile != unwrapped.containingFile) return null
        unparenthesized(property.initializer) to property
    } else {
        unwrapped to (unwrapped ?: return null)
    }

    val qualifiedCall = candidate as? KtDotQualifiedExpression ?: return null
    val call = qualifiedCall.selectorExpression as? KtCallExpression ?: return null
    val callee = call.calleeExpression as? KtNameReferenceExpression ?: return null
    if (callee.getReferencedName() != "startsWith" || call.valueArguments.isEmpty()) return null
    if (analyze(call) { call.resolveToCall() } == null) return null
    val receiverIsString = analyze(qualifiedCall.receiverExpression) {
        qualifiedCall.receiverExpression.expressionType?.expandedSymbol?.getFQN() == "kotlin.String"
    }
    if (!receiverIsString) return null
    return PrefixTest(reportElement)
}

data class SelectedMember(
    val receiverTarget: PsiElement,
    val memberTarget: PsiElement,
    val memberName: String,
)

fun selectedMember(expression: KtExpression?): SelectedMember? {
    val selection = unparenthesized(expression) as? KtDotQualifiedExpression ?: return null
    val receiver = unparenthesized(selection.receiverExpression) as? KtNameReferenceExpression ?: return null
    val receiverTarget = receiver.reference?.resolve() ?: return null
    val memberReference = when (val selector = selection.selectorExpression) {
        is KtNameReferenceExpression -> selector
        is KtCallExpression -> selector.calleeExpression as? KtNameReferenceExpression
        else -> null
    } ?: return null
    val memberTarget = memberReference.reference?.resolve() ?: return null
    return SelectedMember(receiverTarget, memberTarget, memberReference.getReferencedName())
}

fun isOppositeAccessorPair(first: SelectedMember, second: SelectedMember): Boolean {
    if (first.receiverTarget != second.receiverTarget || first.memberTarget == second.memberTarget) return false
    fun accessorKind(name: String): String? {
        val lowerName = name.lowercase()
        return when {
            lowerName == "getter" -> "get"
            lowerName == "setter" -> "set"
            else -> null
        }
    }
    val firstKind = accessorKind(first.memberName) ?: return false
    val secondKind = accessorKind(second.memberName) ?: return false
    return firstKind != secondKind
}

val accessorResolutionReliesOnNamePrefix = localInspection { psiFile, inspection ->
    val reportedSources = mutableSetOf<PsiElement>()

    psiFile.descendantsOfType<KtIfExpression>().forEach { conditional ->
        val prefixTest = resolvedStringPrefixTest(conditional.condition) ?: return@forEach
        val thenMember = selectedMember(conditional.then) ?: return@forEach
        val elseMember = selectedMember(conditional.`else`) ?: return@forEach
        if (!isOppositeAccessorPair(thenMember, elseMember)) return@forEach
        if (reportedSources.add(prefixTest.reportElement)) {
            inspection.registerProblem(
                prefixTest.reportElement,
                "Getter-versus-setter selection relies on a name-prefix convention; match the requested declaration or signature instead",
            )
        }
    }

    psiFile.descendantsOfType<KtWhenExpression>().forEach { conditional ->
        val prefixTest = resolvedStringPrefixTest(conditional.subjectExpression) ?: return@forEach
        val branches = conditional.entries.filter { !it.isElse }.mapNotNull { selectedMember(it.expression) }
        if (branches.size != 2 || !isOppositeAccessorPair(branches[0], branches[1])) return@forEach
        if (reportedSources.add(prefixTest.reportElement)) {
            inspection.registerProblem(
                prefixTest.reportElement,
                "Getter-versus-setter selection relies on a name-prefix convention; match the requested declaration or signature instead",
            )
        }
    }
}

listOf(
    InspectionKts(
        id = "accessor-resolution-relies-on-name-prefix",
        localTool = accessorResolutionReliesOnNamePrefix,
        name = "Accessor resolution relies on a name prefix",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)