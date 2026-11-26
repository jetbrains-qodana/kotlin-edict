private data class ClassId(val fqName: String)
private data class JavaClass(val members: Map<String, Int>)
private data class ResolutionContext(
    val staticStarImports: List<String>,
    val resolutionModes: List<String>,
    val classes: Map<Pair<String, String>, ClassId>,
    val adapters: Map<ClassId, JavaClass>,
    val externalFields: Map<Pair<String, String>, Int>,
)

private sealed interface MemberResolutionResult {
    data class Constant(val value: Int) : MemberResolutionResult
    data object Unresolved : MemberResolutionResult
}

private fun resolveImportedClassName(name: String, mode: String, context: ResolutionContext): ClassId? =
    context.classes[name to mode]
private fun classifierAdapterFor(classId: ClassId, context: ResolutionContext): JavaClass? = context.adapters[classId]
private fun resolveExternalField(owner: String, memberName: String, context: ResolutionContext): MemberResolutionResult? =
    context.externalFields[owner to memberName]?.let(MemberResolutionResult::Constant)

private fun resolveSimpleName(name: String, context: ResolutionContext): MemberResolutionResult {
    ownerLoop@ for (owner in context.staticStarImports) {
        for (mode in context.resolutionModes) {
            val classId = resolveImportedClassName(owner, mode, context) ?: continue@ownerLoop
            val javaClass = classifierAdapterFor(classId, context)
            javaClass?.members?.get(name)?.let { return MemberResolutionResult.Constant(it) }
        }
        resolveExternalField(owner, name, context)?.let { return it }
    }
    return MemberResolutionResult.Unresolved
}

private val result = resolveSimpleName(
    "PORT",
    ResolutionContext(
        staticStarImports = listOf("sample.ConstantsKt"),
        resolutionModes = listOf("source", "binary"),
        classes = emptyMap(),
        adapters = emptyMap(),
        externalFields = mapOf(("sample.ConstantsKt" to "PORT") to 8080),
    ),
)
