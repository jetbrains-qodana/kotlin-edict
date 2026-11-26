data class ClassId(val fqName: String)

data class ResolutionContext(
    val singleTypeImports: Map<String, ClassId>,
    val classes: Map<ClassId, JavaClass>,
)

data class JavaClass(val staticMembers: Set<String>)

data class StaticMemberReference(
    val qualifier: String,
    val qualifierClassId: ClassId?,
    val memberName: String,
)

sealed interface MemberResolutionResult {
    data object Found : MemberResolutionResult
    data class Unresolved(val reference: StaticMemberReference? = null) : MemberResolutionResult
}

class LightNode(val names: List<String>)

class LightTree {
    fun referenceNameParts(node: LightNode): List<String>? = node.names.takeIf { it.isNotEmpty() }
}

fun resolveQualifiedMemberReference(
    nameParts: List<String>,
    context: ResolutionContext,
): StaticMemberReference {
    val qualifier = nameParts.dropLast(1).joinToString(".")
    val classId = context.singleTypeImports[qualifier] ?: ClassId(qualifier)
    return StaticMemberReference(qualifier, classId, nameParts.last())
}

class ConstantEvaluator(
    private val tree: LightTree,
    private val resolutionContext: ResolutionContext,
) {
    internal fun resolveReference(node: LightNode): MemberResolutionResult {
        val nameParts = tree.referenceNameParts(node) ?: return MemberResolutionResult.Unresolved()
        if (nameParts.size == 1) return MemberResolutionResult.Unresolved()
        val reference = resolveQualifiedMemberReference(nameParts, resolutionContext)
        val resolvedClassId = reference.qualifierClassId
        if (resolvedClassId != null) {
            val javaClass = resolutionContext.classes[resolvedClassId]
            if (javaClass != null && reference.memberName in javaClass.staticMembers) {
                return MemberResolutionResult.Found
            }
        }
        return MemberResolutionResult.Unresolved(reference)
    }
}

fun importedClassQualifierIsResolvedBeforeMemberSearch(): MemberResolutionResult {
    val sdkConstants = ClassId("com.android.SdkConstants")
    val context = ResolutionContext(
        singleTypeImports = mapOf("SdkConstants" to sdkConstants),
        classes = mapOf(sdkConstants to JavaClass(setOf("R_CLASS"))),
    )
    return ConstantEvaluator(LightTree(), context)
        .resolveReference(LightNode(listOf("SdkConstants", "R_CLASS")))
}
