import com.intellij.psi.PsiElement
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.kdoc.psi.api.KDoc
import org.jetbrains.kotlin.kdoc.psi.impl.KDocLink
import org.jetbrains.kotlin.kdoc.psi.impl.KDocName
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtSuperExpression
import org.jetbrains.kotlin.psi.KtThisExpression
import org.jetbrains.kotlin.psi.KtTypeParameter
import org.jetbrains.kotlin.psi.KtUserType

val htmlDescription = """
    <html><body>
    Reports KDoc that appears to restate a function signature, spell out opposite values of a flag,
    or narrate identifiers and operations visible in the function body rather than explaining its contract.
    These checks use wording and local source structure; review the marked passage before removing it.
    </body></html>
""".trimIndent()

val wordPattern = Regex("[A-Za-z][A-Za-z0-9]*")
val identifierPattern = Regex("[A-Za-z_][A-Za-z0-9_]*")
val lowerUpper = Regex("([a-z0-9])([A-Z])")
val acronymEnd = Regex("(?<=[A-Z])(?=[A-Z][a-z])")
val linkPattern = Regex("\\[([A-Za-z_][A-Za-z0-9_]*)]")
val linkedParameterModifier = Regex(
    "\\b(?:specified|supplied|provided|passed)\\s+(\\[([A-Za-z_][A-Za-z0-9_]*)])",
    RegexOption.IGNORE_CASE,
)
val generalWords = setOf(
    "a", "an", "and", "any", "are", "as", "at", "be", "by", "for", "from", "given", "in", "into", "is", "it",
    "its", "of", "on", "or", "the", "this", "to", "value", "whether", "with", "return", "convert"
)
val genericActions = setOf("apply", "build", "check", "compute", "create", "find", "get", "make", "read", "set", "update", "write")
val contractPattern = Regex(
    "\\b(?:always|atomically|because|caller|condition|default|except\\w*|if|instead|in[- ]place|may|must|never|new|" +
        "nullable|original|override\\w*|preserve\\w*|require\\w*|terminal|unless|until|where|wrap\\w*)\\b",
    RegexOption.IGNORE_CASE,
)
val orderPattern = Regex("\\b(?:first|then|next|finally|otherwise)\\b", RegexOption.IGNORE_CASE)
val flagValues = Regex("`(true|false)`\\s+([^`]+?)[,;]\\s*(?:and\\s+)?`(true|false)`\\s+([^`]+)$")
val opposites = Regex("\\b(?:non|not)[ -]+([a-z]+)\\b")

fun words(text: String): Set<String> {
    val separated = acronymEnd.replace(lowerUpper.replace(text, "$1 $2"), " ")
    return wordPattern.findAll(separated).map { it.value.lowercase() }.filterNot { it in generalWords }.map { word ->
        when {
            word.endsWith("ies") && word.length > 4 -> word.dropLast(3) + "y"
            word.endsWith("s") && word.length > 3 && !word.endsWith("ss") -> word.dropLast(1)
            else -> word
        }
    }.filterNot { it in generalWords }.toSet()
}

data class Passage(val offset: Int, val lines: List<String>) {
    val prose: String = lines.joinToString(" ")
}

fun passages(text: String): List<Passage> {
    val result = mutableListOf<Passage>()
    val lines = mutableListOf<String>()
    var offset = 0
    var passageOffset = 0
    fun flush() {
        if (lines.isNotEmpty()) {
            result += Passage(passageOffset, lines.toList())
            lines.clear()
        }
    }
    for (line in text.lineSequence()) {
        val start = line.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
        val marker = when {
            line.startsWith("/**", start) -> 3
            line.startsWith("*/", start) -> 0
            line.startsWith("*", start) -> 1
            else -> 0
        }
        val afterMarker = line.substring(start + marker)
        val content = afterMarker.removeSuffix("*/").trim()
        if (content.startsWith("@")) break
        if (content.startsWith("```") || content.startsWith("~~~")) return emptyList()
        if (content.isEmpty()) {
            flush()
        } else {
            if (lines.isEmpty()) {
                passageOffset = offset + start + marker + afterMarker.indexOfFirst { !it.isWhitespace() }
            }
            lines += content
        }
        offset += line.length + 1
    }
    flush()
    return result
}

fun referencedDeclaration(element: PsiElement): PsiElement? = element.references.singleOrNull()?.resolve()?.navigationElement

class DocLinks(private val doc: KDoc) {
    private val names by lazy {
        doc.descendantsOfType<KDocName>().filter { it.parent is KDocLink && it.getQualifier() == null }
            .groupBy { it.getNameText() }
    }
    private val resolved = mutableMapOf<String, PsiElement?>()

    fun target(name: String): PsiElement? {
        if (name !in resolved) {
            resolved[name] = names[name]?.firstOrNull()?.let(::referencedDeclaration)
        }
        return resolved[name]
    }
}

fun linkNames(prose: String): Set<String> = linkPattern.findAll(prose).map { it.groupValues[1] }.toSet()

fun repeatsFlagValues(
    function: KtNamedFunction,
    passage: Passage,
    parameters: Map<String, KtParameter>,
    links: DocLinks,
): Boolean {
    val prose = passage.prose.lowercase()
    val match = flagValues.find(prose) ?: return false
    val (first, firstClause, second, secondClause) = match.destructured
    if (first == second) return false
    val name = linkNames(passage.prose).filter { it in parameters }.singleOrNull() ?: return false
    val parameter = parameters[name] ?: return false
    val flagWords = words(name)
    val positive = if (first == "true") firstClause else secondClause
    val negative = if (first == "false") firstClause else secondClause
    val positiveWords = words(positive)
    val declarationWords = words(function.name.orEmpty())
    val echoedAction = words(wordPattern.find(firstClause)?.value.orEmpty()) intersect declarationWords
    val mirrored = opposites.findAll(negative).any { opposite ->
        val noun = opposite.groupValues[1]
        if (noun !in flagWords || noun !in positiveWords) return@any false
        val negativeWords = words(negative.replaceRange(opposite.range, noun))
        val shared = positiveWords intersect negativeWords
        if (shared.size < 2) return@any false
        positiveWords == negativeWords ||
            if (first == "true") positiveWords - echoedAction == negativeWords
            else negativeWords - echoedAction == positiveWords
    }
    if (!mirrored || links.target(name) != parameter) return false
    return analyze(parameter) { parameter.symbol.returnType.isBooleanType }
}

fun isShortRestatement(
    function: KtNamedFunction,
    passage: Passage,
    parameters: Map<String, KtParameter>,
    links: DocLinks,
    ownerNames: MutableMap<KtClassOrObject, Set<String>>,
): Boolean {
    val prose = passage.prose
    if (prose.length > 200 || contractPattern.containsMatchIn(prose) || prose.any { it in "<>+=;" }) return false
    val plainProse = linkPattern.replace(prose, "")
    if (plainProse.isBlank()) return false
    val nameWords = words(function.name ?: return false)
    val coreName = nameWords - genericActions
    val predicate = prose.startsWith("Whether ", ignoreCase = true) || prose.startsWith("Returns `true` when ", ignoreCase = true)
    if ('`' in prose && !predicate) return false
    val comparisonProse = if (predicate) {
        prose.replace("`true` when ", "", ignoreCase = true)
    } else prose
    val docWords = words(comparisonProse)
    if (docWords.size !in 2..20) return false
    val owner = (function.parent as? KtClassBody)?.parent as? KtClassOrObject
    val ownerWords = owner?.let { ownerNames.getOrPut(it) { words(it.name.orEmpty()) } }.orEmpty()
    val signatureWords = nameWords + parameters.keys.flatMap(::words) +
        words(function.receiverTypeReference?.text.orEmpty()) + words(function.typeReference?.text.orEmpty())
    fun isVisibleWord(word: String) = word in signatureWords || word in ownerWords
    val novelWords = docWords.filterNot(::isVisibleWord).toSet()
    val linkedNames = linkNames(prose)
    fun linksResolve() = linkedNames.all { links.target(it) != null }
    if (prose.count { it == '[' } != linkPattern.findAll(prose).count() || "](" in prose || "][" in prose) return false
    if (coreName.isNotEmpty() && docWords.containsAll(coreName) && linkedNames.all { words(it).all(::isVisibleWord) }) {
        if (novelWords.isEmpty()) return linksResolve()
        val extraWord = novelWords.singleOrNull()
        if (predicate && linkedNames.isNotEmpty() && extraWord != null && !extraWord.endsWith("ly")) {
            val withoutParameterModifiers = linkedParameterModifier.replace(comparisonProse) { match ->
                val name = match.groupValues[2]
                val parameter = parameters[name]
                if (parameter != null && links.target(name) == parameter) match.groupValues[1] else match.value
            }
            if (extraWord !in words(withoutParameterModifiers)) return linksResolve()
            val subject = comparisonProse.substringBefore('[')
            val firstCore = wordPattern.findAll(subject).firstOrNull { words(it.value).any { word -> word in coreName } }
            if (firstCore != null && extraWord in words(subject.substring(0, firstCore.range.first))) return linksResolve()
        }
        if (prose.startsWith("Returns only ", ignoreCase = true) && coreName.size >= 2 &&
            novelWords == setOf("only")
        ) return linksResolve()
    }
    if (coreName.isEmpty() && prose.startsWith("Returns ", ignoreCase = true) && linkedNames.size >= 2) {
        if (novelWords.isEmpty()) return linksResolve()
    }
    val body = function.bodyExpression ?: return false
    if (body is KtBlockExpression || body.textLength > 160 || '"' in body.text || '\'' in body.text) return false
    val bodyWords = words(body.text)
    return (docWords intersect bodyWords).size >= 2 &&
        bodyWords.containsAll(novelWords) &&
        (predicate || linkedNames.isNotEmpty()) && linksResolve()
}

fun initializerCallee(property: KtProperty): KtNameReferenceExpression? {
    val initializer = property.initializer
    val call = ((initializer as? KtQualifiedExpression)?.selectorExpression ?: initializer) as? KtCallExpression
    return call?.calleeExpression as? KtNameReferenceExpression
}

fun repeatsOrderedInitializers(
    prose: String,
    locals: Map<String, KtProperty>,
    statementOrder: Map<KtProperty, Int>,
    initializerReferences: MutableMap<KtProperty, Boolean>,
): Boolean {
    val plainProse = linkPattern.replace(prose, "")
    if ('[' in plainProse || ']' in plainProse) return false
    var firstLocalIndex = Int.MAX_VALUE
    var orderedLocals = false
    var repeatsCall = false
    for (stage in orderPattern.split(plainProse).drop(1)) {
        val identifiers = identifierPattern.findAll(stage).map { it.value }.toSet()
        val stageLocals = identifiers.mapNotNull(locals::get)
        if (stageLocals.any { statementOrder.getValue(it) > firstLocalIndex }) orderedLocals = true
        for (local in stageLocals) {
            firstLocalIndex = minOf(firstLocalIndex, statementOrder.getValue(local))
            val callee = initializerCallee(local) ?: continue
            if (callee.getReferencedName() in identifiers &&
                initializerReferences.getOrPut(local) { referencedDeclaration(callee) != null }
            ) repeatsCall = true
        }
    }
    return orderedLocals && repeatsCall
}

fun walkThrough(function: KtNamedFunction, passages: List<Passage>, parameters: Set<String>, links: DocLinks): Passage? {
    val body = function.bodyExpression as? KtBlockExpression ?: return null
    if (body.textLength > 4000) return null
    val localStatements = body.statements.filterIsInstance<KtProperty>()
    val locals = localStatements.mapNotNull { property -> property.name?.let { it to property } }.toMap()
    if (locals.isEmpty()) return null
    val statementOrder by lazy { localStatements.withIndex().associate { (index, statement) -> statement to index } }
    val bodyReferences by lazy {
        body.descendantsOfType<KtNameReferenceExpression>().filter {
            val parent = it.parent
            parent !is KtUserType && parent !is KtThisExpression && parent !is KtSuperExpression
        }.groupBy { it.getReferencedName() }
    }
    val initializerReferences = mutableMapOf<KtProperty, Boolean>()
    val linkedBodyReferences = mutableMapOf<String, Boolean>()
    for (passage in passages) {
        val prose = passage.prose
        val orderWords = orderPattern.findAll(prose).map { it.value.lowercase() }.toSet()
        val orderCount = orderWords.size
        val bulleted = passage.lines.count { it.startsWith("- ") || it.startsWith("* ") } >= 3
        if (orderCount >= 2 || bulleted) {
            val requiredNames = if (orderCount >= 3 || bulleted) 2 else 3
            val plainLocalNames = identifierPattern.findAll(linkPattern.replace(prose, ""))
                .map { it.value }.filter { it in locals }.toSet()
            if (plainLocalNames.size >= requiredNames) return passage
            val otherLocalNames = linkNames(prose).filter { it in locals && it !in plainLocalNames }
            if (plainLocalNames.size + otherLocalNames.size >= requiredNames &&
                plainLocalNames.size + otherLocalNames.count { links.target(it) == locals[it] } >= requiredNames
            ) return passage
            if (orderCount >= 2 && "otherwise" !in orderWords && plainLocalNames.size >= 2 &&
                repeatsOrderedInitializers(prose, locals, statementOrder, initializerReferences)
            ) return passage
        }
        if (passage.lines.size >= 2 && orderCount > 0 && passages.size >= 3) {
            val candidateLinks = linkNames(prose).filter { it !in parameters && it !in locals }
            if (candidateLinks.size < 2) continue
            val repeatedLinks = candidateLinks.filter { it in bodyReferences }
            if (repeatedLinks.size < 2) continue
            val linkedBodyNames = repeatedLinks.count { name ->
                linkedBodyReferences.getOrPut(name) {
                    val target = links.target(name)
                    target != null && target !is KtTypeParameter &&
                        bodyReferences[name].orEmpty().any { referencedDeclaration(it) == target }
                }
            }
            if (linkedBodyNames >= 2) return passage
        }
    }
    return null
}

val kdocInspection = localInspection { psiFile, inspection ->
    if (psiFile !is KtFile) return@localInspection
    val ownerNames = mutableMapOf<KtClassOrObject, Set<String>>()
    for (function in psiFile.descendantsOfType<KtNamedFunction>()) {
        val doc = function.docComment ?: continue
        if (doc.textLength > 6000) continue
        val sections = passages(doc.text)
        if (sections.isEmpty()) continue
        val parameters = function.valueParameters.mapNotNull { parameter -> parameter.name?.let { it to parameter } }.toMap()
        val links = DocLinks(doc)
        val passage = sections.firstOrNull { repeatsFlagValues(function, it, parameters, links) }
            ?: sections.singleOrNull()?.takeIf { isShortRestatement(function, it, parameters, links, ownerNames) }
            ?: walkThrough(function, sections, parameters.keys, links)
            ?: continue
        val highlight = psiFile.findElementAt(doc.textRange.startOffset + passage.offset) ?: doc
        inspection.registerProblem(highlight, "KDoc appears to repeat the declaration or implementation")
    }
}

listOf(
    InspectionKts(
        id = "kdoc-repeats-implementation-details",
        localTool = kdocInspection,
        name = "KDoc appears to repeat declaration or implementation details",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
