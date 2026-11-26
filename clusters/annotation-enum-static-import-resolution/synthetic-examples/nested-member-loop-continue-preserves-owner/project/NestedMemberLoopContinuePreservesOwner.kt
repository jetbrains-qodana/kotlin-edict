private data class MemberCandidate(val name: String, val value: Int?)
private data class JavaClass(val members: List<MemberCandidate>)
private data class ResolutionContext(
    val staticStarImports: List<String>,
    val classes: Map<String, JavaClass>,
    val externalFields: Map<Pair<String, String>, Int>,
)

private sealed interface MemberResolutionResult {
    data class Constant(val value: Int) : MemberResolutionResult
    data object Unresolved : MemberResolutionResult
}

private fun resolveExternalReference(className: String, memberName: String, context: ResolutionContext): MemberResolutionResult? =
    context.externalFields[className to memberName]?.let(MemberResolutionResult::Constant)

private fun resolveSimpleName(name: String, context: ResolutionContext): MemberResolutionResult {
    for (className in context.staticStarImports) {
        val javaClass = context.classes[className]
        if (javaClass != null) {
            for (candidate in javaClass.members) {
                val value = candidate.value ?: continue
                if (candidate.name == name) return MemberResolutionResult.Constant(value)
            }
        }
        resolveExternalReference(className, name, context)?.let { return it }
    }
    return MemberResolutionResult.Unresolved
}

private val facadeResult = resolveSimpleName(
    "PORT",
    ResolutionContext(
        staticStarImports = listOf("sample.ConstantsKt"),
        classes = mapOf("sample.ConstantsKt" to JavaClass(listOf(MemberCandidate("OTHER", null)))),
        externalFields = mapOf(("sample.ConstantsKt" to "PORT") to 8080),
    ),
)
