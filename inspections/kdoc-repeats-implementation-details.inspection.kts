import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiElement
import org.jetbrains.kotlin.analysis.api.components.resolveToCall
import org.jetbrains.kotlin.analysis.api.resolution.singleFunctionCallOrNull
import org.jetbrains.kotlin.analysis.api.session.analyze
import org.jetbrains.kotlin.analysis.api.symbols.KaConstructorSymbol
import org.jetbrains.kotlin.analysis.api.symbols.symbol
import org.jetbrains.kotlin.analysis.api.types.KaErrorType
import org.jetbrains.kotlin.analysis.api.types.KaFunctionType
import org.jetbrains.kotlin.analysis.api.types.KaStandardTypeClassIds
import org.jetbrains.kotlin.analysis.api.types.classId
import org.jetbrains.kotlin.kdoc.psi.api.KDoc
import org.jetbrains.kotlin.kdoc.psi.impl.KDocLink
import org.jetbrains.kotlin.kdoc.psi.impl.KDocName
import org.jetbrains.kotlin.kdoc.psi.impl.KDocSection
import org.jetbrains.kotlin.kdoc.psi.impl.KDocTag
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtBlockExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtClassBody
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtEnumEntry
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtObjectDeclaration
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtSuperExpression
import org.jetbrains.kotlin.psi.KtThisExpression
import org.jetbrains.kotlin.psi.KtTypeParameter
import org.jetbrains.kotlin.psi.KtUserType
import org.jetbrains.kotlin.psi.KtValueArgument
import org.jetbrains.kotlin.psi.KtWhenExpression

val htmlDescription = """
    <html><body>
    Reports KDoc that appears to restate a function signature, spell out opposite values of a flag,
    or narrate identifiers and operations visible in the function body rather than explaining its contract.
    Also reports parameter and return descriptions that repeat identifier wording, unlabeled opening links to the documented class itself,
    clauses that simply repeat a class or interface's declaration kind, and case lists that echo distinct getter results.
    These checks use wording and local source structure; review the marked text before removing it.
    </body></html>
""".trimIndent()

val wordPattern = Regex("[A-Za-z][A-Za-z0-9]*")
val identifierPattern = Regex("[A-Za-z_][A-Za-z0-9_]*")
val parameterDescription = Regex("[A-Za-z][A-Za-z0-9_]*(?:[ \t]+[A-Za-z][A-Za-z0-9_]*)*\\.?")
val parameterRelation = Regex("\\b(?:as|at|by|for|from|in|into|on|to|with)\\b", RegexOption.IGNORE_CASE)
val alternativeResult = Regex("\\b(?:either|or|otherwise)\\b", RegexOption.IGNORE_CASE)
val resultRelation = Regex("\\b(?:by|from|in|into|on|to|with)\\b", RegexOption.IGNORE_CASE)
val lowerUpper = Regex("([a-z0-9])([A-Z])")
val acronymEnd = Regex("(?<=[A-Z])(?=[A-Z][a-z])")
val linkPattern = Regex("\\[([A-Za-z_][A-Za-z0-9_]*)]")
val linkedInput = Regex("\\b(?:from|using|with)\\s+\\[([A-Za-z_][A-Za-z0-9_]*)]", RegexOption.IGNORE_CASE)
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
val sequentialOrder = Regex("\\b(?:first|then|next|finally)\\b", RegexOption.IGNORE_CASE)
val helperStep = Regex("\\s*(?:calls?\\s+|invokes?\\s+)?\\[([A-Za-z_][A-Za-z0-9_]*)]\\s*+(?:[.,;]\\s*+)?(?:and\\s*+)?", RegexOption.IGNORE_CASE)
val quantifiedSubject = Regex("^Whether\\s+(?:any|an?)\\s+", RegexOption.IGNORE_CASE)
val rationaleClause = Regex("(?:[,;]\\s+so\\b|\\bso that\\b)", RegexOption.IGNORE_CASE)
val flagValues = Regex("`(true|false)`\\s++([^`]+?)[,;]\\s*+(?:and\\s++)?`(true|false)`\\s++([^`]+)$")
val opposites = Regex("\\b(non|not)[ -]++([a-z]+)\\b")
val declarationKindClause = Regex(
    "(?:^\\s*|[,;]\\s+)((?:this(?: declaration)?\\s+is|so)\\s+an?\\s+" +
        "(fun interface|interface|annotation class|enum class|data class|class))(?=\\s*(?:[.;!?]|$))",
    RegexOption.IGNORE_CASE,
)
val getterCaseItem = Regex("^[-*+]\\s+(?:for|when|if|otherwise)\\b", RegexOption.IGNORE_CASE)
val bracketedLabel = Regex("\\[[^\\[\\]]++\\]")

fun wordTokens(text: String, keepResultRelations: Boolean = false): Sequence<String> {
    val separated = acronymEnd.replace(lowerUpper.replace(text, "$1 $2"), " ")
    fun isIgnored(word: String): Boolean = word in generalWords && (!keepResultRelations || !resultRelation.matches(word))
    return wordPattern.findAll(separated).map { it.value.lowercase() }.filterNot(::isIgnored).map { word ->
        when {
            word.endsWith("ies") && word.length > 4 -> word.dropLast(3) + "y"
            word.endsWith("s") && word.length > 3 && !word.endsWith("ss") -> word.dropLast(1)
            else -> word
        }
    }.filterNot(::isIgnored)
}

fun words(text: String): Set<String> = wordTokens(text).toSet()

data class Passage(val offset: Int, val lines: List<String>, val lineOffsets: List<Int> = emptyList()) {
    val prose: String = lines.joinToString(" ")
}

fun passages(text: String): List<Passage> {
    val result = mutableListOf<Passage>()
    val lines = mutableListOf<String>()
    val lineOffsets = mutableListOf<Int>()
    var offset = 0
    var passageOffset = 0
    var fence: Char? = null
    var fenceWidth = 0
    fun flush() {
        if (lines.isNotEmpty()) {
            result += Passage(passageOffset, lines.toList(), lineOffsets.toList())
            lines.clear()
            lineOffsets.clear()
        }
    }
    for (line in text.lineSequence()) {
        val lineOffset = offset
        offset += line.length + 1
        val start = line.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
        val marker = when {
            line.startsWith("/**", start) -> 3
            line.startsWith("*/", start) -> 0
            line.startsWith("*", start) -> 1
            else -> 0
        }
        val afterMarker = line.substring(start + marker)
        val content = afterMarker.removeSuffix("*/").trim()
        val first = content.firstOrNull()
        val width = if (first == '`' || first == '~') content.indexOfFirst { it != first }.let {
            if (it < 0) content.length else it
        } else 0
        if (fence != null) {
            if (first == fence && width >= fenceWidth && width == content.length) fence = null
            continue
        }
        if (width >= 3) {
            flush()
            fence = first
            fenceWidth = width
            continue
        }
        if (content.startsWith("@")) break
        if (content.isEmpty()) {
            flush()
        } else {
            val contentOffset = lineOffset + start + marker + afterMarker.indexOfFirst { !it.isWhitespace() }
            if (lines.isEmpty()) {
                passageOffset = contentOffset
            }
            lines += content
            lineOffsets += contentOffset
        }
    }
    flush()
    return result
}

fun repeatedDeclarationKind(doc: KDoc, declaration: KtClass): Int? {
    val kind = when {
        declaration.isInterface() && declaration.hasModifier(KtTokens.FUN_KEYWORD) -> "fun interface"
        declaration.isInterface() -> "interface"
        declaration.isAnnotation() -> "annotation class"
        declaration.isEnum() -> "enum class"
        declaration.hasModifier(KtTokens.DATA_KEYWORD) -> "data class"
        else -> "class"
    }
    for (passage in passages(doc.text)) {
        if (passage.lines.any { it.startsWith(">") || '`' in it || '"' in it || '\\' in it }) continue
        for ((index, line) in passage.lines.withIndex()) {
            for (match in declarationKindClause.findAll(line)) {
                val clause = match.groups[1] ?: continue
                if (!match.groupValues[2].equals(kind, ignoreCase = true)) continue
                if (line.drop(clause.range.last + 1).isBlank() && index < passage.lines.lastIndex) continue
                val offset = passage.lineOffsets[index] + clause.range.first
                return doc.textRange.startOffset + offset
            }
        }
    }
    return null
}

fun referencedDeclaration(element: PsiElement): PsiElement? = element.references.singleOrNull()?.resolve()?.navigationElement

data class GetterCase(val offset: Int, val plainWords: Set<String>, val links: List<KDocName>)

fun repeatedGetterCases(doc: KDoc, property: KtProperty): Int? {
    if (!property.hasModifier(KtTokens.PRIVATE_KEYWORD)) return null
    val getterBody = property.getter?.bodyExpression as? KtWhenExpression ?: return null
    val entries = getterBody.entries
    if (getterBody.textLength > 2000 || entries.size < 2) return null
    val propertyWords = words(property.name.orEmpty())
    val docStart = doc.textRange.startOffset
    val linksByOffset by lazy { doc.descendantsOfType<KDocLink>().associateBy { it.textRange.startOffset - docStart } }
    val caseLists = passages(doc.text).mapNotNull { passage ->
        val caseLines = passage.lines.indices.filter { getterCaseItem.containsMatchIn(passage.lines[it]) }
        if (caseLines.size < 2 || caseLines.first() == 0) return@mapNotNull null
        caseLines.map { index ->
            val line = passage.lines[index]
            val offset = passage.lineOffsets[index]
            val links = bracketedLabel.findAll(line).mapNotNull { match ->
                val link = linksByOffset[offset + match.range.first]
                if (link?.text == match.value) link.children.filterIsInstance<KDocName>().singleOrNull() else null
            }.toList()
            GetterCase(offset, words(bracketedLabel.replace(line, " ")) - propertyWords, links)
        }
    }
    if (caseLists.isEmpty()) return null
    val allCaseWords = caseLists.asSequence().flatten().flatMap { it.plainWords }.toSet()
    val linkedNames = caseLists.asSequence().flatten().flatMap { item -> item.links.map { it.getNameText() } }.toSet()
    val branchesByWord = mutableMapOf<String, MutableSet<Int>>()
    val branchesByTarget = mutableMapOf<PsiElement, MutableSet<Int>>()
    val namesInResults = mutableSetOf<String>()
    for ((branch, entry) in entries.withIndex()) {
        ProgressManager.checkCanceled()
        val result = entry.expression ?: continue
        val references = sequenceOf(result).filterIsInstance<KtNameReferenceExpression>() +
            result.descendantsOfType<KtNameReferenceExpression>().asSequence()
        for (reference in references) {
            val name = reference.getReferencedName()
            val word = name.lowercase()
            val matchesPlain = word in allCaseWords && branch !in branchesByWord[word].orEmpty()
            val matchesLink = name in linkedNames
            if (!matchesPlain && !matchesLink) continue
            val target = referencedDeclaration(reference) ?: continue
            if (matchesPlain) branchesByWord.getOrPut(word) { mutableSetOf() }.add(branch)
            if (matchesLink) {
                namesInResults += name
                branchesByTarget.getOrPut(target) { mutableSetOf() }.add(branch)
            }
        }
    }
    for (items in caseLists) {
        val distinct = items.mapNotNull { item ->
            val plainMatches = item.plainWords.asSequence().flatMap { branchesByWord[it].orEmpty() }
            val linkMatches = item.links.asSequence().filter { it.getNameText() in namesInResults }
                .mapNotNull(::referencedDeclaration).flatMap { branchesByTarget[it].orEmpty() }
            (plainMatches + linkMatches).distinct().take(2).toList().singleOrNull()?.let { item.offset to it }
        }
        if (distinct.map { it.second }.distinct().size >= 2) {
            return doc.textRange.startOffset + distinct.minOf { it.first }
        }
    }
    return null
}

fun redundantSelfLink(doc: KDoc, declaration: KtClassOrObject): KDocLink? {
    val className = declaration.name ?: return null
    val section = doc.getDefaultSection()
    val docText = doc.text
    val opening = docText.indexOfFirst { !it.isWhitespace() && it != '/' && it != '*' }
    return section.children.asSequence().filterIsInstance<KDocLink>().firstOrNull { link ->
        val start = link.textRange.startOffset - doc.textRange.startOffset
        if (start != opening) return@firstOrNull false
        val name = link.children.filterIsInstance<KDocName>().singleOrNull() ?: return@firstOrNull false
        if (name.getNameText() != className || link.text != "[${name.text}]") return@firstOrNull false
        val end = start + link.textLength
        if (docText.getOrNull(start - 1) == ']' || docText.getOrNull(start - 1) == '\\' ||
            docText.getOrNull(end) == '[' || docText.getOrNull(end) == '('
        ) return@firstOrNull false
        referencedDeclaration(name) == declaration
    }
}

fun repeatedParameterDescription(
    function: KtNamedFunction,
    doc: KDoc,
    parameters: Map<String, KtParameter>,
): KDocTag? {
    if (parameters.isEmpty()) return null
    val directCallsByCallee by lazy {
        val body = function.bodyExpression as? KtBlockExpression
        if (body == null || body.textLength > 4000) emptyMap() else {
            body.statements.filterIsInstance<KtCallExpression>().mapNotNull { call ->
                val callee = call.calleeExpression as? KtNameReferenceExpression ?: return@mapNotNull null
                val calleeWords = words(callee.getReferencedName()).toList()
                if (calleeWords.firstOrNull() !in genericActions) return@mapNotNull null
                calleeWords.drop(1) to call
            }.groupBy({ it.first }, { it.second })
        }
    }
    val repeatedNames = mutableSetOf<String>()
    return doc.descendantsOfType<KDocTag>().firstOrNull { tag ->
        if (tag is KDocSection || tag.name != "param") return@firstOrNull false
        val parameterName = tag.getSubjectName() ?: return@firstOrNull false
        val parameter = parameters[parameterName] ?: return@firstOrNull false
        val content = tag.getContent().trim()
        fun subjectResolves(): Boolean {
            val name = tag.getSubjectLink()?.children?.filterIsInstance<KDocName>()?.singleOrNull() ?: return false
            return referencedDeclaration(name) == parameter
        }
        if (repeatsFlagValues(function, content, parameter, allowLeadingContext = false, ::subjectResolves)) return@firstOrNull true
        if (content.length > 100 || !parameterDescription.matches(content) || parameterRelation.containsMatchIn(content)) {
            return@firstOrNull false
        }
        if (!repeatedNames.add(parameterName)) return@firstOrNull false
        val nameWords = words(parameterName).toList()
        val contentWords = words(content).toList()
        if (nameWords.isEmpty()) return@firstOrNull false
        if (nameWords.toSet() != contentWords.toSet()) {
            if (contractPattern.containsMatchIn(content) || contentWords.size != nameWords.size + 1 ||
                contentWords.takeLast(nameWords.size) != nameWords
            ) return@firstOrNull false
            val repeatsCallWording = directCallsByCallee[contentWords].orEmpty().any { call ->
                val callee = call.calleeExpression as? KtNameReferenceExpression ?: return@any false
                val argument = call.valueArguments.singleOrNull()?.getArgumentExpression() as? KtNameReferenceExpression
                    ?: return@any false
                if (argument.getReferencedName() != parameterName) return@any false
                val target = referencedDeclaration(callee) as? KtNamedFunction ?: return@any false
                target.containingFile == function.containingFile && referencedDeclaration(argument) == parameter
            }
            if (!repeatsCallWording) return@firstOrNull false
        }
        subjectResolves()
    }
}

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
    content: String,
    parameter: KtParameter,
    allowLeadingContext: Boolean,
    subjectResolves: () -> Boolean,
): Boolean {
    if (content.length > 600 || contractPattern.containsMatchIn(content) || rationaleClause.containsMatchIn(content)) return false
    val prose = content.lowercase()
    val match = (if (allowLeadingContext) flagValues.find(prose) else flagValues.matchEntire(prose)) ?: return false
    val (first, firstClause, second, secondClause) = match.destructured
    if (first == second) return false
    val flagWords = words(parameter.name ?: return false)
    val positive = if (first == "true") firstClause else secondClause
    val negative = if (first == "false") firstClause else secondClause
    val positiveWords = words(positive)
    val declarationWords = words(function.name.orEmpty())
    val echoedAction = words(wordPattern.find(firstClause)?.value.orEmpty()) intersect declarationWords
    val wordCounts = wordTokens(negative).groupingBy { it }.eachCount()
    val matchingNegators = listOf("non", "not").filterTo(mutableSetOf()) { negator ->
        val negativeWords = if (wordCounts[negator] == 1) wordCounts.keys - negator else wordCounts.keys
        if ((positiveWords intersect negativeWords).size < 2) return@filterTo false
        positiveWords == negativeWords ||
            if (first == "true") positiveWords - echoedAction == negativeWords
            else negativeWords - echoedAction == positiveWords
    }
    val mirrored = matchingNegators.isNotEmpty() && opposites.findAll(negative).any { opposite ->
        val (negator, noun) = opposite.destructured
        negator in matchingNegators && noun in flagWords && noun in positiveWords
    }
    if (!mirrored || !subjectResolves()) return false
    return analyze(parameter) { parameter.symbol.returnType.classId == KaStandardTypeClassIds.BOOLEAN }
}

fun repeatsResultRelation(prose: String, functionName: String): Boolean {
    val proseTokens = wordTokens(prose, keepResultRelations = true).toList()
    val nameTokens = wordTokens(functionName, keepResultRelations = true).toList()
    return proseTokens == nameTokens || (nameTokens.firstOrNull() in genericActions && proseTokens == nameTokens.drop(1))
}

fun isShortRestatement(
    function: KtNamedFunction,
    passage: Passage,
    parameters: Map<String, KtParameter>,
    links: DocLinks,
    ownerNames: MutableMap<KtClassOrObject, Set<String>>,
    returnTag: Boolean = false,
): Boolean {
    val prose = passage.prose
    if (prose.length > 200 || contractPattern.containsMatchIn(prose) || prose.any { it in "<>+=;" }) return false
    val plainProse = linkPattern.replace(prose, "")
    if (plainProse.isBlank()) return false
    val functionName = function.name ?: return false
    if (returnTag) {
        if (alternativeResult.containsMatchIn(plainProse)) return false
        if (resultRelation.containsMatchIn(plainProse) && !repeatsResultRelation(prose, functionName)) return false
    }
    val nameWords = words(functionName)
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
    val declarationWords = nameWords + parameters.keys.flatMap(::words)
    val typeNames = listOfNotNull(function.receiverTypeReference, function.typeReference).asSequence()
        .flatMap { it.descendantsOfType<KtUserType>() }
        .mapNotNull { it.referenceExpression }
        .map { it to words(it.getReferencedName()) }
        .toList()
    val typeWords = typeNames.flatMapTo(mutableSetOf()) { it.second }
    val signatureWords = declarationWords + typeWords
    fun isVisibleWord(word: String) = word in signatureWords || word in ownerWords
    val novelWords = docWords.filterNot(::isVisibleWord).toSet()
    val linkedNames = linkNames(prose)
    val typeEvidenceResolves by lazy {
        val remaining = (docWords intersect typeWords) - declarationWords - ownerWords
        val unverified = remaining.toMutableSet()
        for ((reference, referenceWords) in typeNames) {
            if (unverified.isEmpty()) break
            if (referenceWords.any { it in unverified } && referencedDeclaration(reference) != null) {
                unverified.removeAll(referenceWords)
            }
        }
        unverified.isEmpty()
    }
    fun linksResolve() = typeEvidenceResolves && linkedNames.all { links.target(it) != null }
    if (prose.count { it == '[' } != linkPattern.findAll(prose).count() || "](" in prose || "][" in prose) return false
    if (coreName.isNotEmpty() && docWords.containsAll(coreName) && linkedNames.all { words(it).all(::isVisibleWord) }) {
        if (novelWords.isEmpty()) return linksResolve()
        val extraWord = novelWords.singleOrNull()
        if (predicate && linkedNames.isNotEmpty() && extraWord != null && !extraWord.endsWith("ly")) {
            val modifierSubjectNames = mutableSetOf<String>()
            val withoutParameterModifiers = linkedParameterModifier.replace(comparisonProse) { match ->
                val name = match.groupValues[2]
                val link = match.groupValues[1]
                if (name !in parameters || extraWord !in words(match.value.removeSuffix(link))) match.value else {
                    modifierSubjectNames += name
                    link
                }
            }
            if (extraWord !in words(withoutParameterModifiers) &&
                modifierSubjectNames.all { links.target(it) == parameters.getValue(it) }
            ) return linksResolve()
            val quantifier = quantifiedSubject.find(comparisonProse)
            val action = nameWords.firstOrNull()
            if (!returnTag && quantifier != null && action != null && linkedNames.all { it in parameters }) {
                val rest = comparisonProse.substring(quantifier.range.last + 1)
                val verb = wordPattern.findAll(rest).firstOrNull { action in words(it.value) }
                if (verb != null) {
                    val subject = words(rest.substring(0, verb.range.first))
                    val remainder = words(rest.substring(verb.range.first))
                    if (subject.lastOrNull() == extraWord && subject.any { it in ownerWords && it !in signatureWords } &&
                        extraWord !in remainder && remainder.containsAll(coreName) &&
                        typeEvidenceResolves && linkedNames.all { links.target(it) == parameters.getValue(it) }
                    ) return true
                }
            }
        }
        if (prose.startsWith("Returns only ", ignoreCase = true) && coreName.size >= 2 &&
            novelWords == setOf("only")
        ) return linksResolve()
    }
    if (returnTag) return false
    if (coreName.isEmpty() && prose.startsWith("Returns ", ignoreCase = true) && linkedNames.size >= 2) {
        if (novelWords.isEmpty()) return linksResolve()
    }
    val body = function.bodyExpression ?: return false
    if (body is KtBlockExpression || body.textLength > 160 || '"' in body.text || '\'' in body.text) return false
    val bodyWords = words(body.text)
    val matchingWords = docWords intersect bodyWords
    if (matchingWords.size < 2 || !bodyWords.containsAll(novelWords) || (!predicate && linkedNames.isEmpty())) return false
    val references = if (body is KtNameReferenceExpression) sequenceOf(body) else body.descendantsOfType<KtNameReferenceExpression>()
    val resolvedWords = mutableSetOf<String>()
    for (reference in references) {
        val matches = words(reference.getReferencedName()) intersect matchingWords
        if (matches.isEmpty()) continue
        if (referencedDeclaration(reference) == null) return false
        resolvedWords += matches
    }
    return resolvedWords.size >= 2 && resolvedWords.containsAll(novelWords) && linksResolve()
}

fun directCallee(expression: PsiElement): KtNameReferenceExpression? {
    val call = ((expression as? KtQualifiedExpression)?.selectorExpression ?: expression) as? KtCallExpression
    return call?.calleeExpression as? KtNameReferenceExpression
}

fun repeatsPrivateCallSequence(
    prose: String,
    calls: List<KtNameReferenceExpression>,
    links: DocLinks,
    function: KtNamedFunction,
): Boolean {
    if (calls.size < 2 || calls.size > 12) return false
    val stages = sequentialOrder.split(prose)
    if (stages.size != calls.size + 1 || stages.first().isNotBlank()) return false
    val names = stages.drop(1).map { helperStep.matchEntire(it)?.groupValues?.get(1) ?: return false }
    if (calls.indices.any { calls[it].getReferencedName() != names[it] }) return false
    return calls.zip(names).all { (callee, name) ->
        val target = referencedDeclaration(callee) as? KtNamedFunction ?: return@all false
        target.containingFile == function.containingFile && target.hasModifier(KtTokens.PRIVATE_KEYWORD) &&
            links.target(name) == target
    }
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
            val callee = local.initializer?.let(::directCallee) ?: continue
            if (callee.getReferencedName() in identifiers &&
                initializerReferences.getOrPut(local) { referencedDeclaration(callee) != null }
            ) repeatsCall = true
        }
    }
    return orderedLocals && repeatsCall
}

fun callbackConstructorInitializers(
    body: KtBlockExpression,
    parameter: KtParameter,
    references: List<KtNameReferenceExpression>,
): Set<String> {
    val candidates = references.map { reference ->
        val argument = reference.parent as? KtValueArgument ?: return emptySet()
        if (argument.getArgumentExpression() != reference) return emptySet()
        val call = argument.parent.parent as? KtCallExpression ?: return emptySet()
        val local = call.parent as? KtProperty ?: return emptySet()
        if (local.parent != body || local.initializer != call) return emptySet()
        val name = local.name ?: return emptySet()
        Triple(reference, call, name)
    }
    val names = mutableSetOf<String>()
    for ((reference, call, name) in candidates) {
        val target = referencedDeclaration(reference) ?: return emptySet()
        if (target != parameter) continue
        val constructorCall = analyze(call) {
            call.resolveToCall()?.singleFunctionCallOrNull()?.signature?.symbol is KaConstructorSymbol
        }
        if (!constructorCall) return emptySet()
        names += name
    }
    return names
}

fun walkThrough(function: KtNamedFunction, passages: List<Passage>, parameters: Map<String, KtParameter>, links: DocLinks): Passage? {
    val body = function.bodyExpression as? KtBlockExpression ?: return null
    if (body.textLength > 4000) return null
    val statements = body.statements
    val localStatements = statements.filterIsInstance<KtProperty>()
    val locals = localStatements.mapNotNull { property -> property.name?.let { it to property } }.toMap()
    val directCalls by lazy { statements.filterIsInstance<KtCallExpression>().mapNotNull(::directCallee) }
    val statementOrder by lazy { localStatements.withIndex().associate { (index, statement) -> statement to index } }
    val bodyReferences by lazy {
        body.descendantsOfType<KtNameReferenceExpression>().filter {
            val parent = it.parent
            parent !is KtUserType && parent !is KtThisExpression && parent !is KtSuperExpression
        }.groupBy { it.getReferencedName() }
    }
    val initializerReferences = mutableMapOf<KtProperty, Boolean>()
    val linkedBodyReferences = mutableMapOf<String, Boolean>()
    val callbackKinds = mutableMapOf<KtParameter, CallbackKind>()
    val callbackInitializers = mutableMapOf<KtParameter, Set<String>>()
    for (passage in passages) {
        val prose = passage.prose
        if (rationaleClause.containsMatchIn(prose)) continue
        val orderWords = orderPattern.findAll(prose).map { it.value.lowercase() }.toSet()
        val orderCount = orderWords.size
        val bulleted = passage.lines.count { it.startsWith("- ") || it.startsWith("* ") } >= 3
        val linkedNames by lazy { linkNames(prose) }
        val documentedInputs by lazy {
            orderPattern.split(prose).flatMap { stage ->
                val identifiers = identifierPattern.findAll(linkPattern.replace(stage, "")).map { it.value }.toSet()
                linkedInput.findAll(stage).map { it.groupValues[1] to identifiers }.toList()
            }.groupBy({ it.first }, { it.second })
        }
        val protectsCallback by lazy {
            linkedNames.any { name ->
                val parameter = parameters[name] ?: return@any false
                val target = links.target(name) ?: return@any true
                if (target != parameter) return@any false
                val kind = callbackKinds.getOrPut(parameter) {
                    analyze(parameter) {
                        when (parameter.symbol.returnType) {
                            is KaErrorType -> CallbackKind.UNKNOWN
                            is KaFunctionType -> CallbackKind.FUNCTION
                            else -> CallbackKind.OTHER
                        }
                    }
                }
                if (kind != CallbackKind.FUNCTION) return@any kind == CallbackKind.UNKNOWN
                val stages = documentedInputs[name] ?: return@any true
                val initializers = callbackInitializers.getOrPut(parameter) {
                    callbackConstructorInitializers(body, parameter, bodyReferences[name].orEmpty())
                }
                stages.none { stage -> stage.any { it in initializers } }
            }
        }
        if (orderCount >= 2 || bulleted) {
            if (orderCount >= 2 && repeatsPrivateCallSequence(prose, directCalls, links, function)) {
                if (protectsCallback) continue
                return passage
            }
            val requiredNames = if (orderCount >= 3 || bulleted) 2 else 3
            val plainLocalNames = identifierPattern.findAll(linkPattern.replace(prose, ""))
                .map { it.value }.filter { it in locals }.toSet()
            if (plainLocalNames.size >= requiredNames) {
                if (protectsCallback) continue
                return passage
            }
            val otherLocalNames = linkedNames.filter { it in locals && it !in plainLocalNames }
            if (plainLocalNames.size + otherLocalNames.size >= requiredNames &&
                plainLocalNames.size + otherLocalNames.count { links.target(it) == locals[it] } >= requiredNames
            ) {
                if (protectsCallback) continue
                return passage
            }
            if (orderCount >= 2 && "otherwise" !in orderWords && plainLocalNames.size >= 2 &&
                repeatsOrderedInitializers(prose, locals, statementOrder, initializerReferences)
            ) {
                if (protectsCallback) continue
                return passage
            }
        }
        if (locals.isNotEmpty() && passage.lines.size >= 2 && orderCount > 0 && passages.size >= 3) {
            val candidateLinks = linkedNames.filter { it !in parameters && it !in locals }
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
            if (linkedBodyNames >= 2 && !protectsCallback) return passage
        }
    }
    return null
}

enum class CallbackKind { FUNCTION, OTHER, UNKNOWN }

val kdocInspection = localInspection { psiFile, inspection ->
    if (psiFile !is KtFile) return@localInspection
    val ownerNames = mutableMapOf<KtClassOrObject, Set<String>>()
    for (declaration in psiFile.descendantsOfType<KtClassOrObject>()) {
        if (declaration is KtObjectDeclaration || declaration is KtEnumEntry) continue
        val doc = declaration.docComment ?: continue
        if (doc.textLength > 6000) continue
        val link = redundantSelfLink(doc, declaration)
        if (link != null) {
            inspection.registerProblem(link, "This KDoc link points to the documented declaration itself")
        } else if (declaration is KtClass) {
            val offset = repeatedDeclarationKind(doc, declaration) ?: continue
            val highlight = psiFile.findElementAt(offset) ?: continue
            inspection.registerProblem(highlight, "This KDoc clause repeats the declaration kind")
        }
    }
    for (property in psiFile.descendantsOfType<KtProperty>()) {
        val doc = property.docComment ?: continue
        if (doc.textLength > 6000) continue
        val offset = repeatedGetterCases(doc, property) ?: continue
        val highlight = psiFile.findElementAt(offset) ?: continue
        inspection.registerProblem(highlight, "This KDoc case list appears to repeat getter branch results")
    }
    for (function in psiFile.descendantsOfType<KtNamedFunction>()) {
        val doc = function.docComment ?: continue
        if (doc.textLength > 6000) continue
        val parameters = function.valueParameters.mapNotNull { parameter -> parameter.name?.let { it to parameter } }.toMap()
        val parameterTag = repeatedParameterDescription(function, doc, parameters)
        if (parameterTag != null) {
            val subject = parameterTag.getSubjectLink() ?: parameterTag
            inspection.registerProblem(subject, "This KDoc parameter description appears to repeat its name or mirror its flag values")
        }
        val links = DocLinks(doc)
        val returnTag = doc.descendantsOfType<KDocTag>().firstOrNull { it !is KDocSection && it.name == "return" }
        if (returnTag != null &&
            isShortRestatement(function, Passage(0, listOf(returnTag.getContent().trim())), parameters, links, ownerNames, returnTag = true)
        ) {
            inspection.registerProblem(returnTag, "This KDoc return description appears to repeat identifier wording")
        }
        val sections = passages(doc.text)
        if (sections.isEmpty()) continue
        val passage = sections.firstOrNull { section ->
            if ('`' !in section.prose) return@firstOrNull false
            val name = linkNames(section.prose).filter { it in parameters }.singleOrNull() ?: return@firstOrNull false
            val parameter = parameters.getValue(name)
            repeatsFlagValues(function, section.prose, parameter, allowLeadingContext = true) { links.target(name) == parameter }
        }
            ?: sections.singleOrNull()?.takeIf { isShortRestatement(function, it, parameters, links, ownerNames) }
            ?: walkThrough(function, sections, parameters, links)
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
