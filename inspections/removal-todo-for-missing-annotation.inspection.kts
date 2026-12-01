import com.intellij.psi.PsiComment
import com.intellij.psi.PsiWhiteSpace
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.psi.KtAnnotation
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtDeclaration
import org.jetbrains.kotlin.psi.KtModifierList
import org.jetbrains.kotlin.psi.KtUserType

val identifier = """[\p{L}_][\p{L}\p{M}\p{N}_]*+"""
val annotationName = """$identifier(?:\.$identifier)*+"""
val issueId = """[A-Z][A-Z0-9]*+-[0-9]++"""
val removalTodo = Regex(
    """^//[ \t]*+(?i:TODO)\b[ \t]*+:?+[ \t]*+""" +
            """(?:(?:$issueId|\($issueId\))(?::[ \t]*+|[ \t]++))?+""" +
            """(?:(?i:should)[ \t]++)?+(?i:remove|drop|delete)[ \t]++""" +
            """(?:`@($annotationName)`|@($annotationName))""" +
            """(?=[ \t]*+(?:[.!?;](?:[ \t]|$)|$)|[ \t]++(?i:if|once|when|unless|until)[ \t]++\S)"""
)

val removalTodoInspection = localInspection { file, inspection ->
    val directNamesByList = mutableMapOf<KtModifierList, Set<String>>()
    val seenGroups = mutableSetOf<KtAnnotation>()

    for (entry in file.descendantsOfType<KtAnnotationEntry>()) {
        val anchor = when (val parent = entry.parent) {
            is KtModifierList -> entry
            is KtAnnotation -> if (seenGroups.add(parent)) parent else continue
            else -> continue
        }
        val modifierList = anchor.parent as? KtModifierList ?: continue
        if (modifierList.parent !is KtDeclaration) continue

        var next = PsiTreeUtil.nextLeaf(anchor, true)
        if (next is PsiWhiteSpace) {
            if (!next.text.all { it == ' ' || it == '\t' }) continue
            next = PsiTreeUtil.nextLeaf(next, true)
        }
        val comment = next as? PsiComment ?: continue
        val match = removalTodo.find(comment.text) ?: continue
        val target = match.groups[1]?.value ?: match.groups[2]?.value ?: continue

        val directNames = directNamesByList.getOrPut(modifierList) {
            analyze(entry) {
                val names = mutableSetOf<String>()
                for (annotation in modifierList.annotationEntries) {
                    val reference = annotation.typeReference ?: return@analyze emptySet()
                    val classId = (reference.type as? KaClassType)?.classId ?: return@analyze emptySet()
                    names += classId.asSingleFqName().asString()
                    names += classId.shortClassName.asString()
                    var userType = reference.typeElement as? KtUserType
                    val writtenName = userType?.referencedName
                    if (writtenName != null) {
                        names += writtenName
                        val segments = mutableListOf<String>()
                        while (userType != null) {
                            val segment = userType.referencedName ?: break
                            segments += segment
                            userType = userType.qualifier
                        }
                        if (userType == null) names += segments.asReversed().joinToString(".")
                    }
                }
                names
            }
        }
        if (directNames.isNotEmpty() && target !in directNames) {
            inspection.registerProblem(comment, "TODO asks to remove @$target, which is not applied directly to this declaration")
        }
    }
}

listOf(
    InspectionKts(
        id = "removal-todo-for-missing-annotation",
        language = "kotlin",
        name = "Removal TODO for an annotation not applied here",
        htmlDescription = """
            <html><body>
            Reports an inline TODO on an annotation that asks to remove an annotation not applied directly to the same declaration.
            A different annotation may supply the named annotation indirectly; the inspection does not determine indirect effects.
            Clarify where the annotation should be removed, or delete the TODO if it no longer applies.
            </body></html>
        """.trimIndent(),
        localTool = removalTodoInspection,
        level = HighlightDisplayLevel.WARNING,
    )
)
