import com.intellij.psi.PsiComment
import org.jetbrains.kotlin.psi.KtFile

val htmlDescription = """
    <html>
    <body>
    Reports Kotlin TODO comments that do not contain a concrete Kotlin issue reference in the form
    <code>KT-&lt;digits&gt;</code>. Keeping the tracking issue in the TODO comment makes the intended follow-up
    traceable; placeholders and references in separate nearby comments do not provide that link.
    </body>
    </html>
""".trimIndent()

val todoWithoutConcreteIssueReference = localInspection { psiFile, inspection ->
    if (psiFile !is KtFile) return@localInspection

    val todoMarker = Regex("\\bTODO\\b")
    val concreteIssueReference = Regex("\\bKT-\\d+\\b")

    psiFile.descendantsOfType<PsiComment>().forEach { comment ->
        val text = comment.text
        if (todoMarker.containsMatchIn(text) && !concreteIssueReference.containsMatchIn(text)) {
            inspection.registerProblem(comment, "TODO comment should contain a concrete KT-<digits> issue reference")
        }
    }
}

listOf(
    InspectionKts(
        id = "todo-missing-concrete-issue-reference",
        localTool = todoWithoutConcreteIssueReference,
        name = "TODO without a concrete issue reference",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
