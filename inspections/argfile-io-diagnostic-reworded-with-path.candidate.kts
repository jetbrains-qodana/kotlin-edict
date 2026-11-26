import com.intellij.psi.PsiMethod
import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtCatchClause
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtStringTemplateExpression

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
    Reports a generic argfile I/O diagnostic that embeds the file's absolute path. The generic read-failure
    diagnostic should preserve its stable wording without exposing the path; the dedicated file-not-found
    diagnostic is responsible for identifying the missing argfile.
    </body>
    </html>
""".trimIndent()

val argfileIoDiagnosticRewordedWithPathInspection = localInspection { psiFile, inspection ->
    if (psiFile !is KtFile) return@localInspection

    psiFile.descendantsOfType<KtCallExpression>().forEach { call ->
        val callee = call.calleeExpression as? KtNameReferenceExpression ?: return@forEach
        if (callee.getReferencedName() != "ArgfileError") return@forEach

        val catchClause = call.parents(withSelf = false)
            .filterIsInstance<KtCatchClause>()
            .firstOrNull() ?: return@forEach
        val caughtType = catchClause.catchParameter?.typeReference ?: return@forEach
        val caughtTypeFqn = analyze(caughtType) {
            caughtType.type.expandedSymbol?.getFQN()
        } ?: return@forEach
        if (caughtTypeFqn != "java.io.IOException") return@forEach

        val diagnosticTypeFqn = analyze(call) {
            call.expressionType?.expandedSymbol?.getFQN()
        } ?: return@forEach
        if (!diagnosticTypeFqn.endsWith("ArgumentParseDiagnostic.ArgfileError")) return@forEach

        val message = call.valueArguments.singleOrNull()?.getArgumentExpression()
            as? KtStringTemplateExpression ?: return@forEach
        val embedsAbsoluteFilePath = message.descendantsOfType<KtNameReferenceExpression>().any { reference ->
            if (reference.getReferencedName() != "absolutePath") return@any false
            val getter = reference.reference?.resolve() as? PsiMethod ?: return@any false
            getter.name == "getAbsolutePath" && getter.containingClass?.qualifiedName == "java.io.File"
        }
        if (!embedsAbsoluteFilePath) return@forEach

        inspection.registerProblem(
            message,
            "Do not include the absolute path in the generic argfile read-failure diagnostic",
        )
    }
}

listOf(
    InspectionKts(
        id = "argfile-io-diagnostic-reworded-with-path",
        localTool = argfileIoDiagnosticRewordedWithPathInspection,
        name = "Generic argfile I/O diagnostic includes an absolute path",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
