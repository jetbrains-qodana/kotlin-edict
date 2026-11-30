import com.intellij.openapi.progress.ProgressManager
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.resolution.successfulConstructorCallOrNull
import org.jetbrains.kotlin.analysis.api.resolution.symbol
import org.jetbrains.kotlin.analysis.api.symbols.KaClassKind
import org.jetbrains.kotlin.analysis.api.symbols.KaEnumEntrySymbol
import org.jetbrains.kotlin.analysis.api.symbols.KaNamedClassSymbol
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.idea.references.mainReference
import org.jetbrains.kotlin.name.ClassId
import org.jetbrains.kotlin.name.FqName
import org.jetbrains.kotlin.psi.KtCallElement
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtNameReferenceExpression
import org.jetbrains.kotlin.psi.KtPsiUtil

val modalityId = ClassId.topLevel(FqName("org.jetbrains.kotlin.descriptors.Modality"))
val effectiveVisibilityId = ClassId.topLevel(FqName("org.jetbrains.kotlin.descriptors.EffectiveVisibility"))
val declarationStatusId = ClassId.topLevel(FqName("org.jetbrains.kotlin.fir.declarations.FirDeclarationStatus"))

val modalityEntries = setOf("FINAL", "OPEN", "ABSTRACT", "SEALED")
val effectiveVisibilityObjects = setOf(
    "PrivateInClass", "Local", "Unknown", "PrivateInFile", "Public", "Internal", "PackagePrivate",
    "ProtectedBound", "InternalProtectedBound",
)

fun KaSession.descriptorMember(reference: KtNameReferenceExpression): Pair<ClassId, String>? {
    return when (val symbol = reference.mainReference.resolveToSymbol()) {
        is KaEnumEntrySymbol -> {
            if (symbol.callableId?.classId != modalityId) return null
            modalityId to symbol.name.asString()
        }
        is KaNamedClassSymbol -> {
            if (symbol.classKind != KaClassKind.OBJECT || symbol.classId?.outerClassId != effectiveVisibilityId) return null
            effectiveVisibilityId to symbol.name.asString()
        }
        else -> null
    }
}

val qualifiedStatusArguments = localInspection { psiFile, inspection ->
    val file = psiFile as? KtFile ?: return@localInspection
    val descriptorAliases = file.importDirectives.mapNotNull { directive ->
        val owner = directive.importedFqName?.parent()
        directive.aliasName?.takeIf { owner == modalityId.asSingleFqName() || owner == effectiveVisibilityId.asSingleFqName() }
    }.toSet()

    for (call in file.descendantsOfType<KtCallElement>()) {
        ProgressManager.checkCanceled()
        val references = call.valueArguments.mapNotNull { argument ->
            val expression = argument.getArgumentExpression() ?: return@mapNotNull null
            val reference = KtPsiUtil.safeDeparenthesize(expression) as? KtNameReferenceExpression ?: return@mapNotNull null
            val name = reference.getReferencedName()
            if (name !in modalityEntries && name !in effectiveVisibilityObjects && name !in descriptorAliases) return@mapNotNull null
            expression to reference
        }
        if (references.isEmpty()) continue

        val findings = analyze(call) {
            val members = references.mapNotNull { (expression, reference) ->
                descriptorMember(reference)?.let { (owner, member) -> Triple(expression, reference, owner to member) }
            }
            if (members.isEmpty()) return@analyze emptyList()
            val constructor = call.resolveToCall()?.successfulConstructorCallOrNull() ?: return@analyze emptyList()
            if (!constructor.symbol.returnType.isSubtypeOf(declarationStatusId)) return@analyze emptyList()
            members.mapNotNull { (expression, reference, descriptor) ->
                val (owner, member) = descriptor
                val parameter = constructor.valueArgumentMapping[expression] ?: constructor.valueArgumentMapping[reference]
                if ((parameter?.returnType as? KaClassType)?.classId != owner) return@mapNotNull null
                reference to "${owner.shortClassName.asString()}.$member"
            }
        }
        for ((reference, qualifiedMember) in findings) {
            inspection.registerProblem(reference, "Qualify the FIR status argument as $qualifiedMember")
        }
    }
}

listOf(
    InspectionKts(
        id = "fir-status-construction-needs-qualified-modality-and-visibility",
        language = "kotlin",
        localTool = qualifiedStatusArguments,
        name = "Unqualified modality or effective visibility in FIR status construction",
        htmlDescription = """
            <html><body>
            Reports unqualified <code>Modality</code> entries and <code>EffectiveVisibility</code> objects
            passed directly to the corresponding parameters of FIR declaration status constructors.
            Write the owner explicitly, such as <code>Modality.FINAL</code> or <code>EffectiveVisibility.Local</code>,
            so that the status argument is readable without inferring its type from the constructor or imports.
            </body></html>
        """.trimIndent(),
        level = HighlightDisplayLevel.WARNING,
    ),
)
