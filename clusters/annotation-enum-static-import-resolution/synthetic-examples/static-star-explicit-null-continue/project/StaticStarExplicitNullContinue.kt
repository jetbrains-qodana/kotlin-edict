private data class ClassId(val fqName: String)
private data class JavaClass(val members: Map<String, Int>)
private data class ResolutionContext(
    val staticStarImports: List<String>,
    val classes: Map<String, ClassId>,
    val adapters: Map<ClassId, JavaClass>,
    val externalFields: Map<Pair<String, String>, Int>,
)

private sealed interface MemberResolutionResult {
    data class Constant(val value: Int) : MemberResolutionResult
    data object Unresolved : MemberResolutionResult
}

private fun resolveImportedClassName(name: String, context: ResolutionContext): ClassId? = context.classes[name]
private fun classifierAdapterFor(classId: ClassId, context: ResolutionContext): JavaClass? = context.adapters[classId]
private fun resolveExternalReference(className: String, memberName: String, context: ResolutionContext): MemberResolutionResult? =
    context.externalFields[className to memberName]?.let(MemberResolutionResult::Constant)

private fun resolveSimpleName(name: String, context: ResolutionContext): MemberResolutionResult {
    for (className in context.staticStarImports) {
        val classId = resolveImportedClassName(className, context)
        if (classId == null) {
            continue
        }
        val javaClass = classifierAdapterFor(classId, context)
        javaClass?.members?.get(name)?.let { return MemberResolutionResult.Constant(it) }
        resolveExternalReference(className, name, context)?.let { return it }
    }
    return MemberResolutionResult.Unresolved
}

private val facadeResult = resolveSimpleName(
    "PORT",
    ResolutionContext(
        staticStarImports = listOf("sample.ConstantsKt"),
        classes = emptyMap(),
        adapters = emptyMap(),
        externalFields = mapOf(("sample.ConstantsKt" to "PORT") to 8080),
    ),
)
