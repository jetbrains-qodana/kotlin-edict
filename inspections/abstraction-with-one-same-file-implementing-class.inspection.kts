import com.intellij.openapi.progress.ProgressManager
import com.intellij.psi.PsiElement
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.symbols.KaCallableSymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaSymbolModality
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtDelegatedSuperTypeEntry
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNamedDeclaration
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtParameter
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtSuperTypeListEntry
import org.jetbrains.kotlin.psi.KtUserType

data class DirectSubtype(val declaration: KtClassOrObject, val entry: KtSuperTypeListEntry)

fun KtClass.isContractCandidate(): Boolean {
    if (nameIdentifier == null || isAnnotation() || hasModifier(KtTokens.SEALED_KEYWORD) ||
        hasModifier(KtTokens.EXPECT_KEYWORD) || hasModifier(KtTokens.ACTUAL_KEYWORD)
    ) return false
    if (isInterface()) return !hasModifier(KtTokens.FUN_KEYWORD)
    return hasModifier(KtTokens.ABSTRACT_KEYWORD) &&
        primaryConstructorParameters.isEmpty() && secondaryConstructors.isEmpty() &&
        declarations.all { declaration ->
            declaration is KtNamedFunction || declaration is KtProperty ||
                (declaration is KtClassOrObject && declaration.nameIdentifier != null &&
                    !declaration.hasModifier(KtTokens.INNER_KEYWORD) && !declaration.hasModifier(KtTokens.COMPANION_KEYWORD))
        }
}

fun KaSession.callable(declaration: KtNamedDeclaration): KaCallableSymbol? = when (declaration) {
    is KtNamedFunction -> declaration.symbol
    is KtProperty -> declaration.symbol
    is KtParameter -> declaration.symbol as? KaCallableSymbol
    else -> null
}

val singleSameFileImplementation = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val classes = file.descendantsOfType<KtClassOrObject>().toList()
    val contracts = classes.filterIsInstance<KtClass>().filter { it.isContractCandidate() }
        .associateWith { contract ->
            contract.declarations.filterIsInstance<KtNamedDeclaration>().filter { it is KtNamedFunction || it is KtProperty }
        }.filterValues { it.isNotEmpty() }
    if (contracts.isEmpty()) return@localInspection
    val contractMemberNames = contracts.values.asSequence().flatten().mapNotNull { it.name }.toSet()

    val findings = analyze(file) {
        val directSubtypes = mutableMapOf<KtClass, MutableList<DirectSubtype>>()
        for (declaration in classes) {
            ProgressManager.checkCanceled()
            for (entry in declaration.superTypeListEntries) {
                val type = entry.typeReference ?: return@analyze emptyList()
                val typeElement = type.typeElement ?: return@analyze emptyList()
                if (typeElement !is KtUserType) continue
                val supertype = type.type.expandedSymbol ?: return@analyze emptyList()
                val contract = supertype.psi as? KtClass ?: continue
                if (contract !in contracts) continue
                directSubtypes.getOrPut(contract) { mutableListOf() }.add(DirectSubtype(declaration, entry))
            }
        }

        val implemented = mutableMapOf<KtClass, Set<PsiElement>>()
        val findings = mutableListOf<PsiElement>()
        for ((contract, subtypes) in directSubtypes) {
            ProgressManager.checkCanceled()
            val subtype = subtypes.singleOrNull() ?: continue
            val implementation = subtype.declaration as? KtClass ?: continue
            if (implementation.isInterface() || implementation.nameIdentifier == null ||
                implementation.parent != contract.parent || subtype.entry is KtDelegatedSuperTypeEntry
            ) continue

            val contractMembers = contracts.getValue(contract)
            val abstractMembers = contractMembers.filter { callable(it)?.modality == KaSymbolModality.ABSTRACT }
            if (abstractMembers.isEmpty() || (!contract.isInterface() && abstractMembers.size != contractMembers.size)) continue

            val overriddenMembers = implemented.getOrPut(implementation) {
                (implementation.declarations.filterIsInstance<KtNamedDeclaration>() + implementation.primaryConstructorParameters)
                    .asSequence()
                    .filter { it.name in contractMemberNames && it.hasModifier(KtTokens.OVERRIDE_KEYWORD) }
                    .mapNotNull { callable(it) }
                    .filter { it.modality != KaSymbolModality.ABSTRACT }
                    .flatMap { it.directlyOverriddenSymbols }
                    .mapNotNull { it.psi }
                    .toSet()
            }
            if (abstractMembers.all { it in overriddenMembers }) {
                contract.nameIdentifier?.let(findings::add)
            }
        }
        findings
    }

    for (name in findings) {
        inspection.registerProblem(name, "This abstraction has one direct subtype in this file, which implements its declared abstract members")
    }
}

listOf(
    InspectionKts(
        id = "abstraction-with-one-same-file-implementing-class",
        language = "kotlin",
        localTool = singleSameFileImplementation,
        name = "Abstraction with one implementing class in the same file",
        htmlDescription = """
            <html><body>
            <p>Reports a Kotlin interface or abstract API class when its only direct subtype in the same file is a sibling
            class that explicitly implements all the abstract members declared by the abstraction.</p>
            <p>If the separate contract is not needed, consider exposing the operations on the implementing class.
            Check callers and subtypes in other files before changing the API; this inspection does not search for them.</p>
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WEAK_WARNING,
    )
)
