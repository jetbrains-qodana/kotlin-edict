import org.intellij.lang.annotations.Language
import com.intellij.psi.PsiNamedElement
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtEnumEntry
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNameReferenceExpression

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
        Reports construction of a <code>PartialLinkageConfig</code> whose directly supplied
        <code>PartialLinkageLogLevel</code> is <code>SILENT</code>. Use the production-default
        <code>DEFAULT</code> level instead of hard-coding silent partial-linkage logging.
    </body>
    </html>
""".trimIndent()

val hardCodedPartialLinkageLogLevelInspection = localInspection { psiFile, inspection ->
    val kotlinFile = psiFile as? KtFile ?: return@localInspection

    kotlinFile.descendantsOfType<KtCallExpression>().forEach { configCall ->
        val configCallee = configCall.calleeExpression as? KtNameReferenceExpression ?: return@forEach
        if (configCallee.getReferencedName() != "PartialLinkageConfig") return@forEach

        val levelReference = configCall.valueArguments.asSequence()
            .mapNotNull { argument ->
                when (val expression = argument.getArgumentExpression()) {
                    is KtNameReferenceExpression -> expression
                    is KtDotQualifiedExpression -> expression.selectorExpression as? KtNameReferenceExpression
                    else -> null
                }
            }
            .firstOrNull { reference -> reference.getReferencedName() == "SILENT" }
            ?: return@forEach

        val configDeclaration = configCallee.reference?.resolve() as? PsiNamedElement ?: return@forEach
        if (configDeclaration.name != "PartialLinkageConfig") return@forEach

        val enumEntry = levelReference.reference?.resolve() as? KtEnumEntry ?: return@forEach
        val enumClass = enumEntry.parent?.parent as? KtClass ?: return@forEach
        if (enumClass.name != "PartialLinkageLogLevel") return@forEach

        inspection.registerProblem(
            levelReference,
            "Use PartialLinkageLogLevel.DEFAULT instead of hard-coding SILENT",
        )
    }
}

listOf(
    InspectionKts(
        id = "hard-coded-partial-linkage-log-level",
        localTool = hardCodedPartialLinkageLogLevelInspection,
        name = "Hard-coded partial-linkage silent log level",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
