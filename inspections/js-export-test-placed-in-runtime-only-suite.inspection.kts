import com.intellij.psi.PsiComment
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedDeclaration
import org.jetbrains.kotlin.psi.KtUserType

val jsExportClass = "kotlin.js.JsExport"

fun PsiComment.directiveText(): String? =
    text.takeIf { it.startsWith("//") }?.drop(2)?.trim()

fun KtFile.hasJsExportAnnotation(): Boolean {
    val exportNames = mutableSetOf("JsExport")
    for (importDirective in importDirectives) {
        if (importDirective.importedFqName?.asString() == jsExportClass) {
            importDirective.aliasName?.let(exportNames::add)
        }
    }
    return descendantsOfType<KtAnnotationEntry>().any { annotation ->
        if (annotation.shortName?.asString() !in exportNames) return@any false
        val userType = annotation.typeReference?.typeElement as? KtUserType ?: return@any false
        val target = userType.referenceExpression?.references?.singleOrNull()?.resolve() as? KtNamedDeclaration
        target?.fqName?.asString() == jsExportClass
    }
}

val jsExportRuntimeOnlyTestInspection = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    var plainBoxDirective: PsiComment? = null
    for (comment in file.children.filterIsInstance<PsiComment>()) {
        when (comment.directiveText()) {
            "RUN_PLAIN_BOX_FUNCTION" -> if (plainBoxDirective == null) plainBoxDirective = comment
            "CHECK_TYPESCRIPT_DECLARATIONS" -> return@localInspection
        }
    }

    val anchor = plainBoxDirective ?: return@localInspection
    if (!file.hasJsExportAnnotation()) return@localInspection
    inspection.registerProblem(
        anchor,
        "This plain-box export test has no declaration-check directive; consider using the TypeScript export suite"
    )
}

listOf(
    InspectionKts(
        id = "js-export-test-placed-in-runtime-only-suite",
        localTool = jsExportRuntimeOnlyTestInspection,
        name = "Plain-box Kotlin/JS export test without a declaration-check directive",
        htmlDescription = """
            <html><body>
            <p>Reports fixtures with <code>RUN_PLAIN_BOX_FUNCTION</code> and a resolved
            <code>kotlin.js.JsExport</code> annotation but no <code>CHECK_TYPESCRIPT_DECLARATIONS</code> directive.
            The inspection does not infer which suite runs the fixture.</p>
            <p>Prefer the TypeScript export suite when an export regression should be checked both at runtime
            and in the generated <code>.d.ts</code> declarations.</p>
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
