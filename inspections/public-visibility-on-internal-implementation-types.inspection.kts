import org.intellij.lang.annotations.Language
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedDeclaration
import org.jetbrains.kotlin.psi.KtObjectDeclaration
import org.jetbrains.kotlin.psi.KtTypeAlias

@Language("HTML")
val htmlDescription = """
    <html>
    <body>
        <p>Reports a public top-level Kotlin type whose name or package identifies it as an implementation detail.
        An <code>Impl</code> type name is an explicit naming convention. An <code>impl</code> or <code>internal</code>
        package segment is a convention for implementation classes and objects. A package name alone is not used to
        flag interfaces, abstract or sealed classes, enums, annotation classes, or type aliases.</p>
        <p>Check whether the type is intended to be public. Consider <code>internal</code> if it is not part of a
        public contract. The inspection does not determine whether other files use the type.</p>
    </body>
    </html>
""".trimIndent()

val publicImplementationType = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val implementationPackage = file.packageFqName.pathSegments().any { segment ->
        segment.asString() == "impl" || segment.asString() == "internal"
    }
    for (declaration in file.declarations) {
        val type = when (declaration) {
            is KtClass, is KtObjectDeclaration, is KtTypeAlias -> declaration as KtNamedDeclaration
            else -> continue
        }
        if (type.hasModifier(KtTokens.INTERNAL_KEYWORD) || type.hasModifier(KtTokens.PRIVATE_KEYWORD) ||
            type.hasModifier(KtTokens.PROTECTED_KEYWORD)
        ) continue

        val identifier = type.nameIdentifier ?: continue
        val implementationName = type.name?.endsWith("Impl") == true
        val implementationInPackage = implementationPackage && when (type) {
            is KtObjectDeclaration -> true
            is KtClass -> !type.isInterface() && !type.hasModifier(KtTokens.ABSTRACT_KEYWORD) &&
                    !type.hasModifier(KtTokens.SEALED_KEYWORD) && !type.hasModifier(KtTokens.ENUM_KEYWORD) &&
                    !type.hasModifier(KtTokens.ANNOTATION_KEYWORD)
            else -> false
        }
        if (implementationName || implementationInPackage) {
            val marker = if (implementationName) "an 'Impl' name suffix" else "an implementation package"
            inspection.registerProblem(identifier, "Public type with $marker; check whether it should be internal")
        }
    }
}

listOf(
    InspectionKts(
        id = "public-visibility-on-internal-implementation-types",
        language = "kotlin",
        localTool = publicImplementationType,
        name = "Public type with implementation naming",
        htmlDescription = htmlDescription,
        level = HighlightDisplayLevel.WARNING,
    )
)
