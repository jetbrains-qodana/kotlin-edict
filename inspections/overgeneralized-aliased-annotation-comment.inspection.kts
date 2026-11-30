import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiComment
import org.jetbrains.kotlin.psi.KtFile

val clauseEnd = Regex("""[.!?](?=\s|$)|;""")
val leadingContrast = Regex("""^\s*(?:unlike|in contrast to|as opposed to)\b[^,]{0,200},\s*""", RegexOption.IGNORE_CASE)
val noMatch = """(?:never|(?:does|do)\s+not|(?:doesn|don)['’]t|cannot|can\s+not|can['’]t)\s+match(?:es)?\b"""
val annotatedPredicate = """`?\bannotated\b`?\s+predicates?\b"""
val nonLocalDeclarations = """\bnon[-\s]?local\s+(?:declarations?|classes?)\b"""
val compilerSubject = """\b(?:compiler|FIR)\b"""
val denial = Regex(
    """$compilerSubject\s+(?:currently\s+)?$noMatch|$compilerSubject.{0,240}\b(?:so|hence|therefore)\s+it\s+$noMatch|""" +
        """$annotatedPredicate(?:\s+(?:on|for)\s+$nonLocalDeclarations)?\s+$noMatch""",
    RegexOption.IGNORE_CASE,
)
val passiveCompilerAgent = """\b(?>FIR(?:\s+compiler\b)?|compiler)\b(?!['’]s\b)"""
val passiveDenial = Regex(
    """\b(?:(?:is|are)\s+(?:not|never)|(?:isn|aren)['’]t|(?:cannot|can['’]t|can\s+never)\s+be)\s+matched\s+by\s+(?:the\s+)?$passiveCompilerAgent""",
    RegexOption.IGNORE_CASE,
)
val disavowal = Regex(
    """^\s*(?:(?:we|you)\s+)?(?:(?:do|should|must)\s+not|(?:don|shouldn|mustn)['’]t|never)\s+(?:assume|infer|conclude|expect|believe|claim|say)\b""",
    RegexOption.IGNORE_CASE,
)
val assertedReason = Regex("""[,—]\s*(?:because|since)\s+""", RegexOption.IGNORE_CASE)
val typeAlias = Regex("""\btype[\s-]*alias(?:es)?\b""", RegexOption.IGNORE_CASE)
val pluginAnnotation = Regex("""\bplugins?\s+annotations?\b""", RegexOption.IGNORE_CASE)
val annotation = Regex("""\bannotations?\b""", RegexOption.IGNORE_CASE)
val predicateContext = Regex("""\b(?:annotated|metaAnnotated)\b""", RegexOption.IGNORE_CASE)
val nonLocalPredicate = Regex("""$annotatedPredicate\s+(?:on|for)\s+$nonLocalDeclarations""", RegexOption.IGNORE_CASE)
val leadingNonLocalScope = Regex("""^\s*(?:on|for)\s+$nonLocalDeclarations\s*,""", RegexOption.IGNORE_CASE)
val annotatedPredicateName = Regex(annotatedPredicate, RegexOption.IGNORE_CASE)
val followUpScope = Regex(
    """^\s*(?:this|that)(?:\s+(?:restriction|limitation|rule|behavior|behaviour|exception))?\s+""" +
        """(?:only\s+(?:applies|holds)|(?:applies|holds)\s+only|is\s+(?:limited|restricted|specific))\s+(?:to|for)\s+$nonLocalPredicate""",
    RegexOption.IGNORE_CASE,
)
val markdownFence = Regex("""^(?:`{3,}|~{3,})""")
val kdocTag = Regex("""^@[A-Za-z]+\b""")

fun mentionsAliasedPluginAnnotations(text: String): Boolean =
    typeAlias.containsMatchIn(text) &&
        (pluginAnnotation.containsMatchIn(text) || (predicateContext.containsMatchIn(text) && annotation.containsMatchIn(text)))

fun claimOffset(clause: String): Int? {
    var assertionStart = leadingContrast.find(clause)?.range?.last?.plus(1) ?: 0
    var assertion = clause.substring(assertionStart)
    if (disavowal.containsMatchIn(assertion)) {
        val reasonStart = assertedReason.find(assertion)?.range?.last?.plus(1) ?: return null
        assertionStart += reasonStart
        assertion = assertion.substring(reasonStart)
    }
    if (!mentionsAliasedPluginAnnotations(assertion)) return null

    val active = denial.find(assertion)
    val passive = passiveDenial.find(assertion)?.takeIf { mentionsAliasedPluginAnnotations(assertion.substring(0, it.range.first)) }
    val match = when {
        active == null -> passive ?: return null
        passive == null || active.range.first < passive.range.first -> active
        else -> passive
    }

    if (nonLocalPredicate.containsMatchIn(assertion) ||
        (leadingNonLocalScope.containsMatchIn(assertion) && annotatedPredicateName.containsMatchIn(assertion))
    ) return null

    return assertionStart + match.range.first
}

fun adjacentCommentLines(source: CharSequence, from: Int, until: Int): Boolean {
    var lineBreak = false
    for (index in from until until) {
        when (source[index]) {
            '\n' -> if (lineBreak) return false else lineBreak = true
            ' ', '\t', '\r' -> Unit
            else -> return false
        }
    }
    return lineBreak
}

data class CommentSegment(val comment: PsiComment, val start: Int)

val aliasMatchingCommentInspection = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val source by lazy { file.text }
    val prose = StringBuilder()
    val segments = mutableListOf<CommentSegment>()

    fun reportClaim(): Boolean {
        if (segments.isEmpty()) return false

        val text = prose.toString()
        var start = 0
        var pending: Int? = null
        for (ending in clauseEnd.findAll(text).map { it.range.first } + sequenceOf(text.length)) {
            ProgressManager.checkCanceled()
            val clause = text.substring(start, ending)
            val isQuestion = text.getOrNull(ending) == '?'
            if (pending != null) {
                if (isQuestion || !followUpScope.containsMatchIn(clause)) break
                pending = null
            }
            if (!isQuestion) pending = claimOffset(clause)?.plus(start)
            start = ending + 1
        }
        if (pending != null) {
            val segment = segments.last { it.start <= pending }
            inspection.registerProblem(segment.comment, "Qualify this claim about matching plugin annotations through type aliases")
        }
        prose.clear()
        segments.clear()
        return pending != null
    }

    fun append(comment: PsiComment, text: String) {
        if (segments.isNotEmpty()) prose.append(' ')
        segments.add(CommentSegment(comment, prose.length))
        prose.append(text)
    }

    fun checkBlockProse(comment: PsiComment, text: String) {
        val isKDoc = text.startsWith("/**")
        val openLength = if (isKDoc) 3 else 2
        if (text.length < openLength + 2 || !text.endsWith("*/")) return

        var fence: String? = null
        for ((index, line) in text.substring(openLength, text.length - 2).lineSequence().withIndex()) {
            ProgressManager.checkCanceled()
            val margin = line.trimStart().removePrefix("*")
            val content = margin.trim()
            if (isKDoc) {
                val marker = markdownFence.find(content)?.value
                val opening = fence
                if (opening != null) {
                    if (marker != null && marker[0] == opening[0] && marker.length >= opening.length && marker.length == content.length) {
                        fence = null
                    }
                    continue
                }
                if (kdocTag.containsMatchIn(content)) break
                if (marker != null) {
                    if (reportClaim()) return
                    fence = marker
                    continue
                }
                if (index > 0 && margin.removePrefix(" ").let { it.startsWith("    ") || it.startsWith('\t') }) {
                    if (reportClaim()) return
                    continue
                }
            }
            if (content.isEmpty()) {
                if (reportClaim()) return
            } else {
                append(comment, content)
            }
        }
        reportClaim()
    }

    var previousLineEnd = -1
    for (comment in file.descendantsOfType<PsiComment>()) {
        ProgressManager.checkCanceled()
        val text = comment.text
        if (text.startsWith("//") && text.length > 2 && text.substring(2).isNotBlank()) {
            val start = comment.textRange.startOffset
            if (previousLineEnd < 0 || !adjacentCommentLines(source, previousLineEnd, start)) reportClaim()
            append(comment, text.substring(2))
            previousLineEnd = comment.textRange.endOffset
        } else {
            reportClaim()
            previousLineEnd = -1
            if (text.startsWith("/*")) checkBlockProse(comment, text)
        }
    }
    reportClaim()
}

listOf(
    InspectionKts(
        id = "overgeneralized-aliased-annotation-comment",
        localTool = aliasMatchingCommentInspection,
        name = "Overbroad comment about plugin annotation matching through type aliases",
        htmlDescription = """
            <html><body>
            Reports Kotlin comments that describe the compiler as not matching plugin annotations through type aliases
            without limiting the claim to <code>annotated</code> predicates on non-local declarations.
            Local classes can be matched against resolved annotations, so a general statement can be misleading.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    ),
)
