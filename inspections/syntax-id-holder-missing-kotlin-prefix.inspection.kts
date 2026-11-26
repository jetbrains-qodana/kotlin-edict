import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedDeclaration
import org.jetbrains.kotlin.psi.KtObjectDeclaration
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtUserType

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
        Reports objects in the <code>org.jetbrains.kotlin</code> package namespace that store syntax token IDs
        but whose names do not start with the full <code>Kotlin</code> prefix. The full language name distinguishes shared syntax-model
        infrastructure from generic platform concepts and from PSI declarations conventionally
        prefixed with <code>Kt</code>.
    </body>
    </html>
""".trimIndent()

val kotlinSyntaxIdHolderNeedsKotlinPrefix = localInspection { psiFile, inspection ->
    val ktFile = psiFile as? KtFile ?: return@localInspection
    val packageName = ktFile.packageFqName.asString()
    if (packageName != "org.jetbrains.kotlin" && !packageName.startsWith("org.jetbrains.kotlin.")) {
        return@localInspection
    }

    ktFile.descendantsOfType<KtObjectDeclaration>().forEach { objectDeclaration ->
        val objectName = objectDeclaration.name ?: return@forEach
        if (objectName.startsWith("Kotlin")) return@forEach
        if (!objectName.contains("Token") ||
            !(objectName.endsWith("Id") || objectName.endsWith("Ids") || objectName.endsWith("Tokens"))
        ) {
            return@forEach
        }

        val storesSyntaxIds = objectDeclaration.declarations
            .filterIsInstance<KtProperty>()
            .any { property ->
                if (!property.hasModifier(KtTokens.CONST_KEYWORD)) return@any false

                val userType = property.typeReference?.typeElement as? KtUserType ?: return@any false
                val declaredType = userType.referenceExpression?.references?.firstOrNull()?.resolve() as? KtNamedDeclaration
                    ?: return@any false
                val typeName = declaredType.name ?: return@any false
                typeName.endsWith("SyntaxId") ||
                    typeName.endsWith("SyntaxIds") ||
                    (!objectName.endsWith("Tokens") &&
                        (typeName.endsWith("TokenId") || typeName.endsWith("TokenIds")))
            }

        if (storesSyntaxIds) {
            inspection.registerProblem(
                objectDeclaration.nameIdentifier ?: objectDeclaration,
                "Kotlin syntax token ID holder names should start with the full 'Kotlin' prefix",
            )
        }
    }
}

listOf(
    InspectionKts(
        id = "syntax-id-holder-missing-kotlin-prefix",
        localTool = kotlinSyntaxIdHolderNeedsKotlinPrefix,
        name = "Kotlin syntax token ID holder lacks the full Kotlin prefix",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
        language = "kotlin",
    )
)
