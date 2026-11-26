import org.intellij.lang.annotations.Language
import com.intellij.psi.PsiNamedElement
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtClass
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

    kotlinFile.descendantsOfType<KtNameReferenceExpression>().forEach { levelReference ->
        if (levelReference.getReferencedName() != "SILENT") return@forEach

        val enumEntry = levelReference.reference?.resolve() as? KtEnumEntry ?: return@forEach
        val enumClass = enumEntry.parent?.parent as? KtClass ?: return@forEach
        if (enumClass.name != "PartialLinkageLogLevel") return@forEach

        val configCall = PsiTreeUtil.getParentOfType(
            levelReference,
            KtCallExpression::class.java,
            true,
        ) ?: return@forEach
        val configCallee = configCall.calleeExpression as? KtNameReferenceExpression ?: return@forEach
        val configDeclaration = configCallee.reference?.resolve() as? PsiNamedElement ?: return@forEach
        if (configDeclaration.name != "PartialLinkageConfig") return@forEach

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