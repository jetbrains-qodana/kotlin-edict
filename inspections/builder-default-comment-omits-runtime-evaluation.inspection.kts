import com.intellij.psi.PsiComment
import com.intellij.psi.PsiElement
import org.jetbrains.kotlin.kdoc.psi.api.KDoc
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtParameterList

val htmlDescription = """
    <html>
    <body>
    Reports comments on <code>@Builder.Default</code> constructor parameters that say a
    default is not evaluatable at compile time but omit an affirmative explanation that
    the builder can calculate the value at runtime. Such comments can incorrectly suggest
    that the default is unsupported even though the builder evaluates it while building.
    </body>
    </html>
""".trimIndent()

fun normalizedCommentText(comments: List<PsiElement>): String = comments
    .joinToString(" ") { comment ->
        comment.text
            .removePrefix("/**")
            .removePrefix("//")
            .removePrefix("/*")
            .removeSuffix("*/")
            .replace(Regex("""(?m)^\s*\*\s?"""), " ")
            .trim()
    }
    .replace(Regex("""\s+"""), " ")
    .lowercase()

fun claimsNoCompileTimeEvaluation(text: String): Boolean {
    val mentionsCompileTime = Regex("""\bcompile[- ]time\b""").containsMatchIn(text)
    val deniesEvaluation =
        Regex("""\b(?:not|cannot|can't|unable)\b[^.!?]{0,100}\bevaluat\w*\b""").containsMatchIn(text) ||
            Regex("""\b(?:isn't|aren't)\b[^.!?]{0,100}\bevaluat\w*\b""").containsMatchIn(text) ||
            Regex("""\bevaluat\w*\b[^.!?]{0,60}\b(?:is\s+)?(?:impossible|not\s+possible|unsupported)\b""").containsMatchIn(text)
    return mentionsCompileTime && deniesEvaluation
}

fun explainsRuntimeBuilderEvaluation(text: String): Boolean {
    if (!Regex("""\bbuilder\b""").containsMatchIn(text)) return false

    val mentionsRuntime = Regex("""\brun[- ]?time\b""").containsMatchIn(text) ||
        Regex("""\bbuild\s*(?:\(\s*\))?\s+is\s+called\b""").containsMatchIn(text) ||
        Regex("""\bat\s+build\s+time\b""").containsMatchIn(text)
    if (!mentionsRuntime) return false

    val capabilityVerb = """(?:calculat|evaluat|comput)\w*"""
    val negation = """(?:cannot|can't|does\s+not|doesn't|will\s+not|won't|is\s+unable|not\s+able|is\s+not|isn't)"""
    val rejectsCapability =
        Regex("""\bbuilder\b[^.!?]{0,100}\b$negation\b[^.!?]{0,60}\b$capabilityVerb\b""").containsMatchIn(text) ||
            Regex("""\b$negation\b[^.!?]{0,60}\b$capabilityVerb\b[^.!?]{0,100}\bbuilder\b""").containsMatchIn(text)
    if (rejectsCapability) return false

    return Regex("""\bbuilder\b[^.!?]{0,140}\b$capabilityVerb\b""").containsMatchIn(text) ||
        Regex("""\b$capabilityVerb\b[^.!?]{0,80}\bby\b[^.!?]{0,40}\bbuilder\b""").containsMatchIn(text)
}

fun KtAnnotationEntry.normalizedName(): String = text
    .filterNot { it.isWhitespace() }
    .substringBefore('(')
    .substringAfter(':')
    .removePrefix("@")

fun KtParameter.isBuilderDefaultParameter(): Boolean {
    if (defaultValue == null) return false
    val hasBuilderDefault = annotationEntries.any { annotation ->
        annotation.normalizedName() == "Builder.Default"
    }
    if (!hasBuilderDefault) return false

    val containingClass = parent?.parent?.parent as? KtClass ?: return false
    return containingClass.annotationEntries.any { annotation ->
        annotation.normalizedName() == "Builder"
    }
}

val inspectionTool = localInspection { psiFile, inspection ->
    val fileText = psiFile.text
    val commentsByParameterList = psiFile.descendantsOfType<PsiComment>()
        .mapNotNull { comment ->
            val parameterList = comment.parent as? KtParameterList ?: return@mapNotNull null
            parameterList to comment
        }
        .groupBy({ it.first }, { it.second })

    psiFile.descendantsOfType<KtParameterList>().forEach { parameterList ->
        val parameters = parameterList.children.filterIsInstance<KtParameter>()
        val comments = commentsByParameterList[parameterList].orEmpty()
        if (parameters.isEmpty()) return@forEach

        parameters.forEach { parameter ->
            val kdoc = parameter.children.filterIsInstance<KDoc>().singleOrNull() ?: return@forEach
            if (!parameter.isBuilderDefaultParameter()) return@forEach

            val commentText = normalizedCommentText(listOf(kdoc))
            if (claimsNoCompileTimeEvaluation(commentText) && !explainsRuntimeBuilderEvaluation(commentText)) {
                inspection.registerProblem(
                    kdoc,
                    "Explain that the builder can calculate this default at runtime"
                )
            }
        }

        if (comments.isEmpty()) return@forEach

        val commentGroups = mutableListOf<MutableList<PsiComment>>()
        comments.forEach { comment ->
            val current = commentGroups.lastOrNull()
            val belongsToCurrent = current?.lastOrNull()?.let { previous ->
                val gap = fileText.substring(previous.textRange.endOffset, comment.textRange.startOffset)
                gap.all { it.isWhitespace() } && gap.count { it == '\n' } <= 1
            } == true
            if (belongsToCurrent) current!!.add(comment) else commentGroups.add(mutableListOf(comment))
        }

        var parameterIndex = 0
        var previousParameter: KtParameter? = null
        commentGroups.forEach { group ->
            val firstComment = group.first()
            val lastComment = group.last()
            while (parameterIndex < parameters.size &&
                parameters[parameterIndex].textRange.endOffset <= firstComment.textRange.startOffset
            ) {
                previousParameter = parameters[parameterIndex]
                parameterIndex++
            }

            val nextParameter = parameters.getOrNull(parameterIndex)
            val leadingParameter = nextParameter?.takeIf { parameter ->
                val gap = fileText.substring(lastComment.textRange.endOffset, parameter.textRange.startOffset)
                gap.all { it.isWhitespace() } && gap.count { it == '\n' } <= 1
            }
            val trailingParameter = previousParameter?.takeIf { parameter ->
                val gap = fileText.substring(parameter.textRange.endOffset, firstComment.textRange.startOffset)
                '\n' !in gap && gap.filterNot { it.isWhitespace() } == ","
            }
            val parameter = trailingParameter ?: leadingParameter ?: return@forEach
            if (!parameter.isBuilderDefaultParameter()) return@forEach

            val commentText = normalizedCommentText(group)
            if (claimsNoCompileTimeEvaluation(commentText) && !explainsRuntimeBuilderEvaluation(commentText)) {
                inspection.registerProblem(
                    firstComment,
                    "Explain that the builder can calculate this default at runtime"
                )
            }
        }
    }
}

listOf(
    InspectionKts(
        id = "builder-default-comment-omits-runtime-evaluation",
        localTool = inspectionTool,
        name = "Builder default comment omits runtime evaluation",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
