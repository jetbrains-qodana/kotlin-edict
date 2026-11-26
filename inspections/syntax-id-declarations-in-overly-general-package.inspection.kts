import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedDeclaration
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtObjectDeclaration
import org.jetbrains.kotlin.psi.KtProperty

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
        Reports Kotlin syntax-identity APIs declared directly in the broad
        <code>org.jetbrains.kotlin</code> package. Syntax ID functions and
        node/token type-ID containers should use a syntax-specific package so
        their ownership is explicit.
    </body>
    </html>
""".trimIndent()

val syntaxIdPackageInspection = localInspection { psiFile, inspection ->
    val ktFile = psiFile as? KtFile ?: return@localInspection
    if (ktFile.packageFqName.asString() != "org.jetbrains.kotlin") return@localInspection

    val declaresSyntaxIdentityApi = ktFile.declarations.any { declaration ->
        val name = (declaration as? KtNamedDeclaration)?.name ?: return@any false
        when (declaration) {
            is KtNamedFunction -> name.endsWith("SyntaxId", ignoreCase = true)
            is KtClassOrObject -> (
                name.endsWith("NodeTypeId") ||
                    name.endsWith("TokenTypeId") ||
                    name.endsWith("TokenId") ||
                    name.endsWith("SyntaxId")
                ) && declaration.declarations.any { member ->
                    fun KtProperty.isConstInt(): Boolean {
                        if (!hasModifier(KtTokens.CONST_KEYWORD)) return false
                        return typeReference?.text in setOf("Int", "kotlin.Int")
                    }

                    when (member) {
                        is KtProperty -> member.isConstInt()
                        is KtObjectDeclaration -> member.isCompanion() &&
                            member.declarations.any { nested ->
                                nested is KtProperty && nested.isConstInt()
                            }
                        else -> false
                    }
                }
            else -> false
        }
    }

    if (declaresSyntaxIdentityApi) {
        val packageDirective = ktFile.packageDirective ?: return@localInspection
        inspection.registerProblem(
            packageDirective,
            "Syntax identity APIs should use a syntax-specific package",
        )
    }
}

listOf(
    InspectionKts(
        id = "syntax-id-declarations-in-overly-general-package",
        localTool = syntaxIdPackageInspection,
        name = "Syntax identity APIs use an overly general package",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    ),
)
