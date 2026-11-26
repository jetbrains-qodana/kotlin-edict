import com.intellij.psi.PsiComment
import org.intellij.lang.annotations.Language

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
    Reports comments that overgeneralize the compiler's handling of compiler-plugin annotations
    used through type aliases. A non-matching claim is accurate only when it is explicitly scoped
    to <code>annotated</code> predicates on non-local declarations.
    </body>
    </html>
""".trimIndent()

fun normalizedCommentText(comments: List<String>): String = comments
    .joinToString(" ") { it.removePrefix("//") }
    .lowercase()
    .replace('`', ' ')
    .replace(Regex("\\s+"), " ")
    .trim()

fun isOvergeneralizedAliasedAnnotationClaim(text: String): Boolean {
    if (!text.contains("type alias") || !text.contains("annotation")) return false

    val claimsNonMatching = Regex("\\bnever\\s+matches?\\b").containsMatchIn(text) ||
        Regex("\\bdoes\\s+not\\s+match\\b").containsMatchIn(text) ||
        Regex("\\bdoesn't\\s+match\\b").containsMatchIn(text) ||
        Regex("\\bdon't\\s+match\\b").containsMatchIn(text)
    if (!claimsNonMatching) return false

    val scopesToAnnotatedPredicate = Regex("\\bannotated\\s+predicates?\\b").containsMatchIn(text)
    val scopesToNonLocalDeclaration = Regex("\\bnon[- ]local\\s+declarations?\\b").containsMatchIn(text)

    // Here the scoped construct is only the contrast; the broad claim follows the comma.
    val scopedConstructIsOnlyContrast = Regex(
        "^unlike\\s+(?:an?\\s+)?annotated\\s+predicate\\s+on\\s+(?:an?\\s+)?non[- ]local\\s+declaration"
    ).containsMatchIn(text)

    return !(scopesToAnnotatedPredicate && scopesToNonLocalDeclaration) || scopedConstructIsOnlyContrast
}

val overgeneralizedAliasedAnnotationCommentInspection = localInspection { psiFile, inspection ->
    val fileText = psiFile.text
    var lineStartOffset = 0
    var groupStartOffset = -1
    val groupLines = mutableListOf<String>()

    fun inspectCurrentGroup() {
        if (groupStartOffset < 0 || !isOvergeneralizedAliasedAnnotationClaim(normalizedCommentText(groupLines))) return
        val elementAtComment = psiFile.findElementAt(groupStartOffset)
        val comment = (elementAtComment as? PsiComment) ?: (elementAtComment?.parent as? PsiComment) ?: return
        inspection.registerProblem(
            comment,
            "Scope this type-alias annotation claim to annotated predicates on non-local declarations"
        )
    }

    fileText.lineSequence().forEach { line ->
        val markerInLine = line.indexOfFirst { !it.isWhitespace() }
        val isLineComment = markerInLine >= 0 && line.startsWith("//", markerInLine)
        if (isLineComment) {
            if (groupStartOffset < 0) groupStartOffset = lineStartOffset + markerInLine
            groupLines.add(line.substring(markerInLine))
        } else {
            inspectCurrentGroup()
            groupStartOffset = -1
            groupLines.clear()
        }
        lineStartOffset += line.length + 1
    }
    inspectCurrentGroup()
}

listOf(
    InspectionKts(
        id = "overgeneralized-aliased-annotation-comment",
        localTool = overgeneralizedAliasedAnnotationCommentInspection,
        name = "Overgeneralized aliased-annotation comment",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
