data class ClassId(val fqName: String)

data class JavaClass(
    val classId: ClassId,
    val staticMembers: Map<String, Any>,
)

data class Imports(val staticStarImports: List<String>)

data class ResolutionContext(
    val imports: Imports,
    val sourceClasses: Map<String, ClassId>,
    val classAdapters: Map<ClassId, JavaClass>,
    val externalFields: Map<Pair<String, String>, Any>,
)

sealed interface MemberResolutionResult {
    data class Constant(val value: Any) : MemberResolutionResult
    data object Unresolved : MemberResolutionResult
}

fun resolveImportedClassName(name: String, context: ResolutionContext): ClassId? =
    context.sourceClasses[name]

fun classifierAdapterFor(classId: ClassId, context: ResolutionContext): JavaClass? =
    context.classAdapters[classId]

class ConstantEvaluator(private val resolutionContext: ResolutionContext) {
    private fun findMember(javaClass: JavaClass, name: String): MemberResolutionResult? =
        javaClass.staticMembers[name]?.let(MemberResolutionResult::Constant)

    private fun resolveExternalReference(className: String, name: String): MemberResolutionResult? =
        resolutionContext.externalFields[className to name]?.let(MemberResolutionResult::Constant)

    fun resolveSimpleName(name: String): MemberResolutionResult {
        for (className in resolutionContext.imports.staticStarImports) {
            val classId = resolveImportedClassName(className, resolutionContext) ?: continue
            val javaClass = classifierAdapterFor(classId, resolutionContext) ?: continue
            findMember(javaClass, name)?.let { return it }
        }
        return MemberResolutionResult.Unresolved
    }
}

fun facadeConstantImportedByStar(): MemberResolutionResult {
    val context = ResolutionContext(
        imports = Imports(staticStarImports = listOf("p.MainKt")),
        sourceClasses = emptyMap(),
        classAdapters = emptyMap(),
        externalFields = mapOf(("p.MainKt" to "FOO") to 42),
    )
    return ConstantEvaluator(context).resolveSimpleName("FOO")
}
