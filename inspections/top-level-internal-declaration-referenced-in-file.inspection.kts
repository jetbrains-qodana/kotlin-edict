import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.analysis.api.KaExperimentalApi
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.resolveSuccessfulSymbol
import org.jetbrains.kotlin.kdoc.psi.impl.KDocName
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtArrayAccessExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtDestructuringDeclarationEntry
import org.jetbrains.kotlin.psi.KtElement
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtForExpression
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtNamedDeclaration
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtOperationReferenceExpression
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtPropertyDelegate

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
        Reports top-level Kotlin functions and properties that use <code>internal</code> visibility and are referenced
        from the same file. A same-file reference can indicate that the declaration is a candidate for narrower
        visibility; callers outside the file must still be considered before changing it to <code>private</code>.
    </body>
    </html>
""".trimIndent()

@OptIn(KaExperimentalApi::class)
val topLevelInternalDeclarationReferencedInFileInspection = localInspection { psiFile, inspection ->
    val ktFile = psiFile as? KtFile ?: return@localInspection

    val relevantDeclarations = ktFile.declarations
        .filterIsInstance<KtNamedDeclaration>()
        .filter { declaration -> declaration is KtNamedFunction || declaration is KtProperty }
        .filter { declaration -> declaration.hasModifier(KtTokens.INTERNAL_KEYWORD) }
    val relevantNames = relevantDeclarations.mapNotNullTo(mutableSetOf()) { declaration -> declaration.name }
    val topLevelNonCallableNames = ktFile.declarations
        .filterIsInstance<KtNamedDeclaration>()
        .filterNot { declaration -> declaration is KtNamedFunction || declaration is KtProperty }
        .mapNotNullTo(mutableSetOf()) { declaration -> declaration.name }
    val sameFileReferencedDeclarations = mutableSetOf<KtNamedDeclaration>()
    ktFile.descendantsOfType<KtElement>().forEach { element ->
        val possibleReferenceNames = when (element) {
            is KDocName -> setOf(element.text.substringAfterLast('.'))
            is KtOperationReferenceExpression -> when (element.text) {
                "+" -> setOf("plus", "unaryPlus")
                "-" -> setOf("minus", "unaryMinus")
                "*" -> setOf("times")
                "/" -> setOf("div")
                "%" -> setOf("rem")
                "++" -> setOf("inc")
                "--" -> setOf("dec")
                "!" -> setOf("not")
                ".." -> setOf("rangeTo")
                "..<" -> setOf("rangeUntil")
                "in", "!in" -> setOf("contains")
                "<", ">", "<=", ">=" -> setOf("compareTo")
                "==", "!=" -> setOf("equals")
                "+=" -> setOf("plusAssign", "plus")
                "-=" -> setOf("minusAssign", "minus")
                "*=" -> setOf("timesAssign", "times")
                "/=" -> setOf("divAssign", "div")
                "%=" -> setOf("remAssign", "rem")
                else -> emptySet()
            }
            is KtArrayAccessExpression -> setOf("get", "set")
            is KtPropertyDelegate -> setOf("provideDelegate", "getValue", "setValue")
            is KtCallExpression -> setOf("invoke")
            is KtForExpression -> setOf("iterator", "hasNext", "next")
            is KtNameReferenceExpression -> setOf(element.getReferencedName())
            else -> emptySet()
        }
        if (possibleReferenceNames.none { name -> name in relevantNames }) return@forEach
        element.references.forEach { reference ->
            val declaration = reference.resolve() as? KtNamedDeclaration ?: return@forEach
            if (
                element is KDocName &&
                (declaration is KtNamedFunction || declaration is KtProperty) &&
                declaration.name in topLevelNonCallableNames
            ) {
                return@forEach
            }
            if (declaration.parent === ktFile) {
                sameFileReferencedDeclarations += declaration
            }
        }
    }
    ktFile.descendantsOfType<KtDestructuringDeclarationEntry>().forEach { entry ->
        val declaration = analyze(entry) {
            entry.resolveSuccessfulSymbol()?.psi as? KtNamedDeclaration
        } ?: return@forEach
        if (declaration.parent === ktFile) {
            sameFileReferencedDeclarations += declaration
        }
    }

    relevantDeclarations
        .filter { declaration -> declaration in sameFileReferencedDeclarations }
        .forEach { declaration ->
            val name = declaration.name ?: return@forEach
            inspection.registerProblem(
                declaration.nameIdentifier ?: declaration,
                "Top-level internal declaration '$name' is referenced from this file; review whether it needs module-wide visibility",
            )
        }
}

listOf(
    InspectionKts(
        id = "top-level-internal-declaration-referenced-in-file",
        language = "kotlin",
        localTool = topLevelInternalDeclarationReferencedInFileInspection,
        name = "Top-level internal declaration referenced in its file",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
    )
)
