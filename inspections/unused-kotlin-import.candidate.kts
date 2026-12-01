import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiPackage
import com.intellij.psi.PsiRecursiveElementWalkingVisitor
import org.jetbrains.kotlin.idea.references.KtReference
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.kdoc.psi.impl.KDocName
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.name.Name
import org.jetbrains.kotlin.psi.KtArrayAccessExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtCollectionLiteralExpression
import org.jetbrains.kotlin.psi.KtDestructuringDeclaration
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtForExpression
import org.jetbrains.kotlin.psi.KtImportDirective
import org.jetbrains.kotlin.psi.KtImportList
import org.jetbrains.kotlin.psi.KtOperationReferenceExpression
import org.jetbrains.kotlin.psi.KtPackageDirective
import org.jetbrains.kotlin.psi.KtPropertyDelegate
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtSimpleNameExpression

fun hasResolvedTarget(directive: KtImportDirective): Boolean {
    val reference = directive.importedReference
    val selector = if (reference is KtQualifiedExpression) reference.selectorExpression else reference
    val leaf = selector as? KtSimpleNameExpression ?: return false
    return leaf.mainReference.multiResolve(false).any { result ->
        val target = result.element
        result.isValidResult && target != null && target !is PsiPackage
    }
}

fun unusedExplicitImports(file: KtFile): List<KtImportDirective> {
    val candidates = file.importDirectives.filter { !it.isAllUnder && it.isValidImport }.groupBy { directive ->
        directive.aliasName?.let(Name::identifier) ?: directive.importedFqName?.shortName()
    }.toMutableMap()
    candidates.remove(null)
    if (candidates.isEmpty()) return emptyList()

    file.accept(object : PsiRecursiveElementWalkingVisitor() {
        override fun visitElement(element: PsiElement) {
            if (candidates.isEmpty() || element is KtImportList || element is KtPackageDirective) return
            ProgressManager.checkCanceled()

            when (element) {
                is KDocName -> candidates.remove(Name.identifier(element.getNameText()))
                is KtSimpleNameExpression -> candidates.remove(element.getReferencedNameAsName())
                is KtDestructuringDeclaration -> {
                    for (index in element.entries.indices) candidates.remove(Name.identifier("component${index + 1}"))
                }
            }
            if (element is KtOperationReferenceExpression && element.getReferencedNameElementType() == KtTokens.EQ) {
                candidates.remove(Name.identifier("assign"))
            } else if (element is KtOperationReferenceExpression || element is KtCallExpression ||
                element is KtArrayAccessExpression || element is KtForExpression ||
                element is KtPropertyDelegate || element is KtCollectionLiteralExpression
            ) {
                for (reference in element.references) {
                    if (reference is KtReference) {
                        for (name in reference.resolvesByNames) candidates.remove(name)
                    }
                }
            }
            super.visitElement(element)
        }
    })

    return candidates.values.flatten().filter { directive ->
        ProgressManager.checkCanceled()
        val path = directive.importedFqName ?: return@filter false
        !path.isRoot && hasResolvedTarget(directive)
    }
}

val unusedKotlinImport = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    unusedExplicitImports(file).forEach { directive ->
        inspection.registerProblem(directive, "Unused import")
    }
}

listOf(
    InspectionKts(
        id = "unused-kotlin-import",
        localTool = unusedKotlinImport,
        name = "Unused explicit Kotlin import",
        htmlDescription = "<html><body>Reports resolved explicit imports whose names cannot be referenced by code or documentation in the Kotlin file. " +
            "Removing unused imports keeps the file's dependencies easier to read.</body></html>",
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    ),
)
