import org.intellij.lang.annotations.Language
import com.intellij.psi.PsiComment
import com.intellij.psi.PsiNamedElement
import org.jetbrains.kotlin.psi.KtAnnotationEntry
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtUserType

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
    Reports Kotlin/JS export tests that use the plain box runner without requesting TypeScript declaration checks.
    These tests should check both runtime behavior and generated TypeScript declarations.
    </body>
    </html>
""".trimIndent()

fun KtAnnotationEntry.resolvesToJsExport(): Boolean {
    if (shortName?.asString() != "JsExport") return false
    val userType = typeReference?.typeElement as? KtUserType ?: return false
    val referencedDeclaration = userType.referenceExpression?.references?.singleOrNull()?.resolve() as? PsiNamedElement
        ?: return false
    return referencedDeclaration.name == "JsExport"
}

val jsExportRuntimeOnlyTestInspection = localInspection { psiFile, inspection ->
    val ktFile = psiFile as? KtFile ?: return@localInspection
    val topLevelComments = ktFile.children.filterIsInstance<PsiComment>()
    val plainBoxDirective = topLevelComments
        .firstOrNull { it.text.trim() == "// RUN_PLAIN_BOX_FUNCTION" }
        ?: return@localInspection
    if (topLevelComments.any { it.text.trim() == "// CHECK_TYPESCRIPT_DECLARATIONS" }) return@localInspection

    val hasJsExportDeclaration = ktFile.descendantsOfType<KtAnnotationEntry>()
        .any { it.resolvesToJsExport() }
    if (!hasJsExportDeclaration) return@localInspection

    inspection.registerProblem(
        plainBoxDirective,
        "This JS export test uses the runtime-only plain box runner; place it in the TypeScript export suite to check generated declarations"
    )
}

listOf(
    InspectionKts(
        id = "js-export-test-placed-in-runtime-only-suite",
        localTool = jsExportRuntimeOnlyTestInspection,
        name = "JS export test uses runtime-only suite",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
