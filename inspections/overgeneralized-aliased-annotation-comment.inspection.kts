import com.intellij.psi.PsiComment
import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.psi.KtFile

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
    Reports comments that make the absolute claim that the compiler does not match
    compiler-plugin annotations used through type aliases. Such comments are misleading
    because matching behavior depends on the predicate and declaration context; document
    the applicable scope instead of saying that matching cannot occur.
    </body>
    </html>
""".trimIndent()

val overgeneralizedAliasedAnnotationComment = localInspection { psiFile, inspection ->
    if (psiFile !is KtFile) return@localInspection

    val comments = psiFile.descendantsOfType<PsiComment>().toList()
    val fileText = psiFile.text
    var index = 0
    while (index < comments.size) {
        val group = mutableListOf(comments[index])
        var nextIndex = index + 1

        while (nextIndex < comments.size) {
            val previous = group.last()
            val next = comments[nextIndex]
            val between = fileText.substring(previous.textRange.endOffset, next.textRange.startOffset)
            val adjacentLineComment = previous.text.startsWith("//") &&
                next.text.startsWith("//") &&
                between.isNotEmpty() &&
                between.all { it.isWhitespace() } &&
                between.count { it == '\n' } == 1
            if (!adjacentLineComment) break
            group += next
            nextIndex++
        }

        val normalized = group.joinToString(" ") { it.text }
            .lowercase()
            .replace(Regex("[^a-z]+"), " ")
            .trim()

        val words = normalized.split(' ')
        val claimStart = words.indices.firstOrNull { wordIndex ->
            val word = words[wordIndex]
            val nextWord = words.getOrNull(wordIndex + 1)
            val thirdWord = words.getOrNull(wordIndex + 2)
            (word == "never" && (nextWord == "match" || nextWord == "matches")) ||
                (word == "does" && nextWord == "not" &&
                    (thirdWord == "match" || thirdWord == "matches")) ||
                (word == "doesn" && nextWord == "t" &&
                    (thirdWord == "match" || thirdWord == "matches"))
        }
        val concernsCompilerPluginAnnotation = "compiler" in normalized &&
            "plugin" in normalized &&
            "annotation" in normalized
        val concernsTypeAlias = "type alias" in normalized
        val annotatedPredicateStart = words.indices.firstOrNull { wordIndex ->
            words[wordIndex] == "annotated" && words.getOrNull(wordIndex + 1)?.startsWith("predicate") == true
        }
        val nonLocalDeclarationStart = words.indices.firstOrNull { wordIndex ->
            words[wordIndex] == "non" && words.getOrNull(wordIndex + 1) == "local" &&
                words.getOrNull(wordIndex + 2)?.startsWith("declaration") == true
        }
        val unlikeStart = words.indexOf("unlike")
        val scopeIsContrast = unlikeStart >= 0 && annotatedPredicateStart != null &&
            unlikeStart < annotatedPredicateStart && annotatedPredicateStart - unlikeStart <= 3
        val isScopedToAnnotatedNonLocalDeclarations = annotatedPredicateStart != null &&
            nonLocalDeclarationStart != null && nonLocalDeclarationStart > annotatedPredicateStart &&
            !scopeIsContrast

        if (claimStart != null &&
            concernsCompilerPluginAnnotation &&
            concernsTypeAlias &&
            !isScopedToAnnotatedNonLocalDeclarations
        ) {
            inspection.registerProblem(
                group.first(),
                "Scope this claim: compiler-plugin annotations used through type aliases can match in some contexts"
            )
        }

        index = nextIndex
    }
}

listOf(
    InspectionKts(
        id = "overgeneralized-aliased-annotation-comment",
        localTool = overgeneralizedAliasedAnnotationComment,
        name = "Overgeneralized aliased annotation matching comment",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)