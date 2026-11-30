import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiComment
import com.intellij.psi.util.PsiTreeUtil

val todoMarker = Regex("""^[ \t]*(?:\*+[ \t]*)?(TODO)(?![\p{L}\p{N}_])""", RegexOption.IGNORE_CASE)
val kdocFence = Regex("""^[ \t]*(?:\*[ \t]*)?(`{3,}|~{3,})""")
val issueReference = Regex(
    """(?<![\p{L}\p{N}_-])(?:KT|KTIJ|IDEA)-[1-9][0-9]*(?![\p{L}\p{N}_-])""" +
        """|https?://youtrack\.jetbrains\.com/issue/[A-Z][A-Z0-9]*-[1-9][0-9]*(?![\p{L}\p{N}_-])""" +
        """|https?://github\.com/[\w.-]+/[\w.-]+/issues/[1-9][0-9]*(?![\p{L}\p{N}_-])""",
)

val missingTodoIssueInspection = localInspection { psiFile, inspection ->
    PsiTreeUtil.processElements(psiFile) { element ->
        ProgressManager.checkCanceled()
        if (element is PsiComment) {
            val text = element.text
            val openingLength = when {
                text.startsWith("/**") -> 3
                text.startsWith("/*") || text.startsWith("//") -> 2
                else -> 0
            }
            var lineOffset = openingLength
            var openFence: String? = null
            for (line in text.substring(openingLength).splitToSequence('\n')) {
                ProgressManager.checkCanceled()
                val fence = if (openingLength == 3) kdocFence.find(line)?.groups?.get(1) else null
                val insideFence = openFence != null
                if (fence != null) {
                    val delimiter = fence.value
                    val remainder = line.substring(fence.range.last + 1)
                    val currentFence = openFence
                    if (currentFence == null && (delimiter.first() != '`' || '`' !in remainder)) {
                        openFence = delimiter
                    } else if (currentFence != null && delimiter.startsWith(currentFence) && remainder.isBlank()) {
                        openFence = null
                    }
                }
                val marker = if (!insideFence && openFence == null) todoMarker.find(line)?.groups?.get(1) else null
                if (marker != null && issueReference.find(line, marker.range.last + 1) == null) {
                    val target = element.findElementAt(lineOffset + marker.range.first) ?: element
                    inspection.registerProblem(target, "TODO has no issue reference on its line")
                    break
                }
                lineOffset += line.length + 1
            }
        }
        true
    }
}

listOf(
    InspectionKts(
        id = "todo-missing-concrete-issue-reference",
        language = "kotlin",
        localTool = missingTodoIssueInspection,
        name = "TODO without an issue reference on the same line",
        htmlDescription = """
            Reports TODO markers that start a line of a Kotlin comment or KDoc prose without a concrete tracking
            reference later on that line. Fenced KDoc code blocks are ignored. Use a numeric Kotlin or IntelliJ tracker ID
            or a direct YouTrack or GitHub issue link.
            IDs on adjacent lines and placeholder IDs such as <code>KT-?</code> do not count.
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
