import com.intellij.psi.PsiPolyVariantReference
import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.resolveSuccessfulSymbol
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtArrayAccessExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDestructuringDeclaration
import org.jetbrains.kotlin.psi.KtElement
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtForExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedDeclaration
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtOperationReferenceExpression
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPropertyDelegate

val operatorNames = mapOf(
    "+" to listOf("plus", "unaryPlus"), "-" to listOf("minus", "unaryMinus"),
    "*" to listOf("times"), "/" to listOf("div"), "%" to listOf("rem"),
    "++" to listOf("inc"), "--" to listOf("dec"), "!" to listOf("not"),
    ".." to listOf("rangeTo"), "..<" to listOf("rangeUntil"),
    "in" to listOf("contains"), "!in" to listOf("contains"),
    "<" to listOf("compareTo"), ">" to listOf("compareTo"),
    "<=" to listOf("compareTo"), ">=" to listOf("compareTo"),
    "+=" to listOf("plusAssign", "plus"), "-=" to listOf("minusAssign", "minus"),
    "*=" to listOf("timesAssign", "times"), "/=" to listOf("divAssign", "div"),
    "%=" to listOf("remAssign", "rem"),
)

@OptIn(KaExperimentalApi::class)
val visibilityReview = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val topLevel = file.declarations
    val candidates = topLevel.filterIsInstance<KtNamedDeclaration>().filter { declaration ->
        (declaration is KtNamedFunction || declaration is KtProperty &&
            declaration.receiverTypeReference == null && declaration.initializer != null &&
            declaration.accessors.all { !it.hasBody() && it.annotationEntries.isEmpty() }) &&
            declaration.nameIdentifier != null &&
            !declaration.hasModifier(KtTokens.PRIVATE_KEYWORD) &&
            !declaration.hasModifier(KtTokens.EXPECT_KEYWORD) &&
            !declaration.hasModifier(KtTokens.ACTUAL_KEYWORD) &&
            !declaration.hasModifier(KtTokens.EXTERNAL_KEYWORD) &&
            declaration.annotationEntries.isEmpty()
    }.toSet()
    if (candidates.isEmpty()) return@localInspection
    val names = candidates.mapNotNullTo(mutableSetOf()) { it.name }
    val found = mutableSetOf<KtNamedDeclaration>()

    for (owner in topLevel) {
        fun record(declaration: KtNamedDeclaration?) {
            if (declaration == null || declaration !in candidates || declaration == owner) return
            if (declaration is KtNamedFunction && !declaration.hasModifier(KtTokens.INTERNAL_KEYWORD) &&
                owner is KtNamedFunction && owner.name == declaration.name && owner.hasModifier(KtTokens.PRIVATE_KEYWORD)
            ) return
            found += declaration
        }

        for (element in owner.descendantsOfType<KtElement>()) {
            if (element is KtDestructuringDeclaration) {
                for ((index, entry) in element.entries.withIndex()) {
                    if ("component${index + 1}" !in names) continue
                    val resolved = entry.references.mapNotNull { it.resolve() as? KtNamedDeclaration }.singleOrNull()
                        ?: analyze(entry) { entry.resolveSuccessfulSymbol()?.psi as? KtNamedDeclaration }
                    record(resolved)
                }
                continue
            }

            val possibleNames = when (element) {
                is KtNameReferenceExpression -> listOf(element.getReferencedName())
                is KtOperationReferenceExpression -> operatorNames[element.text] ?: listOf(element.getReferencedName())
                is KtArrayAccessExpression -> listOf("get", "set")
                is KtCallExpression -> listOf("invoke")
                is KtPropertyDelegate -> listOf("provideDelegate", "getValue", "setValue")
                is KtForExpression -> listOf("iterator", "hasNext", "next")
                else -> continue
            }
            if (possibleNames.none { it in names }) continue
            for (reference in element.references) {
                if (element is KtForExpression && reference is PsiPolyVariantReference) {
                    for (result in reference.multiResolve(false)) {
                        if (result.isValidResult) record(result.element as? KtNamedDeclaration)
                    }
                } else {
                    record(reference.resolve() as? KtNamedDeclaration)
                }
            }
        }
    }

    for (declaration in found) {
        val identifier = declaration.nameIdentifier ?: continue
        inspection.registerProblem(
            identifier,
            "Top-level declaration '${declaration.name}' is referenced in this file; review its visibility after checking for outside callers",
        )
    }
}

listOf(
    InspectionKts(
        id = "non-private-top-level-callable-referenced-in-file",
        language = "kotlin",
        localTool = visibilityReview,
        name = "Non-private top-level callable referenced in its file",
        htmlDescription = """
            <html><body>
            Reports public and internal top-level Kotlin functions and initialized properties with default accessors
            that have a resolved code reference from another declaration in the same file. Annotated declarations,
            external declarations, and expect/actual declarations are excluded. A reference from a private overload
            by itself is not evidence for reviewing the visibility of its same-named public overload.
            This is a prompt to review visibility, not proof that the declaration can be made private.
            Check for uses outside the file and any API obligations first.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
