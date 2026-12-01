import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiComment
import com.intellij.psi.PsiWhiteSpace
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.successfulFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedFunctionSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaVariableSymbol
import org.jetbrains.kotlin.analysis.api.types.KaFunctionType
import org.jetbrains.kotlin.analysis.api.types.KaTypeParameterType
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.*

data class LookupClaim(val subject: List<String>, val member: List<String>, val owner: List<String>)
data class Lookup(val names: List<KtNameReferenceExpression>, val wrapper: KtCallExpression?)

val proseWords = "[a-z]+(?: [a-z]+)*"
val claimStart = "(?:(?:(?:an?|the|this) ($proseWords) )?(?:has|returns|gets|reads)|use|return|get|read) "
val memberOfOwner = Regex(
    "$claimStart(?:the )?($proseWords) (?:of|from) (?:its|the) ($proseWords)\\.?",
    RegexOption.IGNORE_CASE,
)
val possessive = Regex(
    "$claimStart(?:its|the) ($proseWords)['’]s ($proseWords)\\.?",
    RegexOption.IGNORE_CASE,
)
val identifierBoundary = Regex("_+|(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])")
val identifierPrepositions = setOf("at", "by", "for", "from", "in", "of", "on", "to", "with", "without")

fun identifierWords(name: String): List<String> = identifierBoundary.split(name).map { it.lowercase() }

fun readClaim(comment: PsiComment): LookupClaim? {
    if (comment.textLength > 160) return null
    val sentence = comment.text.removePrefix("//").trim()
    val ofMatch = memberOfOwner.matchEntire(sentence)
    val match = ofMatch ?: possessive.matchEntire(sentence) ?: return null
    fun words(index: Int) = match.groupValues[index].lowercase().split(' ').filter { it.isNotEmpty() }
    return if (ofMatch != null) LookupClaim(words(1), words(2), words(3)) else LookupClaim(words(1), words(3), words(2))
}

fun matchesLookupName(identifier: String, phrase: List<String>): Boolean {
    val words = identifierWords(identifier)
    if (words == phrase) return true
    val qualifier = words.indexOfFirst { it in identifierPrepositions }
    val noun = if (qualifier < 0) words else words.subList(0, qualifier)
    return noun.takeLast(phrase.size) == phrase
}

fun describesContainingClass(
    property: KtProperty,
    subject: List<String>,
    classWords: MutableMap<KtClassBody, List<String>>,
): Boolean {
    if (subject.isEmpty()) return true
    val body = property.parent as? KtClassBody ?: return false
    val words = classWords.getOrPut(body) {
        val name = (body.parent as? KtClassOrObject)?.name
        if (name == null || name.length > 160) emptyList() else identifierWords(name)
    }
    var matched = 0
    for (word in words) {
        if (word == subject[matched] && ++matched == subject.size) return true
    }
    return false
}

fun leadingLineComment(property: KtProperty): PsiComment? {
    val comment = property.firstChild as? PsiComment ?: run {
        val gap = property.prevSibling as? PsiWhiteSpace ?: return null
        if (gap.text.count { it == '\n' } != 1) return null
        gap.prevSibling as? PsiComment ?: return null
    }
    if (comment.tokenType != KtTokens.EOL_COMMENT) return null
    val following = PsiTreeUtil.nextLeaf(comment) as? PsiWhiteSpace ?: return null
    if (following.text.count { it == '\n' } != 1) return null
    if (PsiTreeUtil.nextLeaf(following) is PsiComment) return null
    val previous = PsiTreeUtil.prevLeaf(comment) ?: return comment
    if (previous !is PsiWhiteSpace) return null
    val lineBreaks = previous.text.count { it == '\n' }
    if (lineBreaks == 0 && PsiTreeUtil.prevLeaf(previous) != null) return null
    if (lineBreaks == 1 && PsiTreeUtil.prevLeaf(previous) is PsiComment) return null
    return comment
}

fun directValue(expression: KtExpression?): KtExpression? = KtPsiUtil.deparenthesize(expression)

fun readLookup(property: KtProperty): Lookup? {
    val getter = property.getter
    val body = if (getter == null) property.initializer else getter.bodyExpression
    val value = if (body is KtBlockExpression) {
        val returned = body.statements.singleOrNull() as? KtReturnExpression ?: return null
        if (returned.getLabelName() != null) return null
        directValue(returned.returnedExpression)
    } else {
        directValue(body)
    }

    val wrapper = when (value) {
        is KtCallExpression -> value
        is KtDotQualifiedExpression -> value.selectorExpression as? KtCallExpression
        else -> null
    }
    val result = if (wrapper != null) {
        val lambda = wrapper.valueArguments.singleOrNull()?.getArgumentExpression() as? KtLambdaExpression ?: return null
        directValue(lambda.bodyExpression?.statements?.singleOrNull())
    } else {
        value
    }

    var lookup = if (result is KtBinaryExpression && result.operationToken == KtTokens.ELVIS) directValue(result.left) else result
    val names = mutableListOf<KtNameReferenceExpression>()
    while (lookup is KtQualifiedExpression) {
        names += lookup.selectorExpression as? KtNameReferenceExpression ?: return null
        lookup = directValue(lookup.receiverExpression)
    }
    when (lookup) {
        is KtNameReferenceExpression -> names += lookup
        is KtThisExpression -> if (lookup.getLabelName() != null) return null
        else -> return null
    }
    if (names.size < 2) return null
    return Lookup(names.asReversed(), wrapper)
}

fun resolvesAsMemberLookup(property: KtProperty, lookup: Lookup): Boolean = analyze(property) {
    if (lookup.names.any { it.mainReference.resolveToSymbol() !is KaVariableSymbol }) return@analyze false
    val call = lookup.wrapper ?: return@analyze true
    if (call.resolveToCall()?.successfulFunctionCallOrNull() == null) return@analyze false
    val callee = call.calleeExpression as? KtNameReferenceExpression ?: return@analyze false
    val symbol = callee.mainReference.resolveToSymbol() as? KaNamedFunctionSymbol ?: return@analyze false
    if (!symbol.isInline) return@analyze false
    val callback = symbol.valueParameters.singleOrNull()?.returnType as? KaFunctionType ?: return@analyze false
    val callbackResult = callback.returnType as? KaTypeParameterType ?: return@analyze false
    val wrapperResult = symbol.returnType as? KaTypeParameterType ?: return@analyze false
    !callback.hasReceiver && callback.parameterTypes.isEmpty() && callbackResult.symbol == wrapperResult.symbol
}

val inspection = localInspection { file, inspection ->
    val classWords = mutableMapOf<KtClassBody, List<String>>()
    for (property in file.descendantsOfType<KtProperty>()) {
        ProgressManager.checkCanceled()
        if (property.name == null) continue
        val comment = leadingLineComment(property) ?: continue
        val claim = readClaim(comment) ?: continue
        if (!describesContainingClass(property, claim.subject, classWords)) continue
        val lookup = readLookup(property) ?: continue
        val member = lookup.names.last().getReferencedName()
        val owner = lookup.names[lookup.names.lastIndex - 1].getReferencedName()
        if (!matchesLookupName(member, claim.member) || !matchesLookupName(owner, claim.owner)) continue
        if (!resolvesAsMemberLookup(property, lookup)) continue
        inspection.registerProblem(comment, "Comment appears to repeat the member lookup in this property")
    }
}

listOf(
    InspectionKts(
        id = "comment-repeats-property-member-lookup",
        language = "kotlin",
        localTool = inspection,
        name = "Comment repeats a property member lookup",
        htmlDescription = """
            <html><body>
            Reports standalone line comments above a Kotlin property that appear to restate a member lookup visible in its initializer or getter.
            The comment must name the receiver and member using their full identifier words or the ending of the main noun phrase before a qualifier.
            The lookup may use a safe call, appear before a fallback, or appear inside a simple inline callback.
            Consider removing the comment or explaining a reason or constraint that the lookup itself does not convey.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WEAK_WARNING,
    ),
)
