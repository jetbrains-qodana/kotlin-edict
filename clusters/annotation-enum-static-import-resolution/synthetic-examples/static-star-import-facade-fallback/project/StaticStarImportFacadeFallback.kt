private data class FqName(private val value: String) {
    fun asString(): String = value
}

private data class ClassId(val fqName: String)
private data class JavaClass(val classId: ClassId)
private data class JavaImports(val staticStarImports: List<FqName>)
private data class FileContext(val imports: JavaImports)
private data class ResolutionContext(
    val fileContext: FileContext,
    val classes: Map<ClassId, JavaClass>,
    val externalFields: Map<Pair<String, String>, Int>,
)

private sealed interface MemberResolutionResult {
    data class Constant(val value: Int) : MemberResolutionResult
    data object Unresolved : MemberResolutionResult
}

private fun resolveImportedClassName(name: FqName, c: ResolutionContext): ClassId? =
    ClassId(name.asString()).takeIf(c.classes::containsKey)

private fun classifierAdapterFor(classId: ClassId, c: ResolutionContext): JavaClass? = c.classes[classId]

private fun findMember(javaClass: JavaClass, name: String): MemberResolutionResult? = null

private fun resolveExternalReference(
    classQualifier: String,
    qualifierClassId: ClassId?,
    fieldName: String,
    c: ResolutionContext,
): MemberResolutionResult? =
    c.externalFields[classQualifier to fieldName]?.let(MemberResolutionResult::Constant)

private fun resolveSimpleName(name: String, resolutionContext: ResolutionContext): MemberResolutionResult {
    for (className in resolutionContext.fileContext.imports.staticStarImports) {
        val classId = resolveImportedClassName(className, c = resolutionContext)
        val javaClass = classId?.let { classifierAdapterFor(it, c = resolutionContext) }
        if (javaClass != null) {
            findMember(javaClass, name)?.let { return it }
        }
        resolveExternalReference(className.asString(), null, name, resolutionContext)?.let { return it }
    }
    return MemberResolutionResult.Unresolved
}

private val facadeStarImportContext = ResolutionContext(
    fileContext = FileContext(JavaImports(listOf(FqName("p.MainKt")))),
    classes = emptyMap(),
    externalFields = mapOf(("p.MainKt" to "FOO") to 42),
)
private val resolvedFacadeConstant = resolveSimpleName("FOO", facadeStarImportContext)
