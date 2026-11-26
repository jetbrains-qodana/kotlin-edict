private data class FqName(private val value: String) {
    fun asString(): String = value
}

private data class ClassId(val fqName: String)
private data class JavaField(val name: String, val value: Int)
private data class JavaClass(val classId: ClassId, val fields: List<JavaField>)
private data class JavaImports(val staticStarImports: List<FqName>)
private data class FileContext(val imports: JavaImports)
private data class ResolutionContext(
    val fileContext: FileContext,
    val classes: Map<ClassId, JavaClass>,
)

private sealed interface MemberResolutionResult {
    data class Constant(val value: Int) : MemberResolutionResult
    data object Unresolved : MemberResolutionResult
}

private fun resolveImportedClassName(name: FqName, c: ResolutionContext): ClassId? =
    ClassId(name.asString()).takeIf(c.classes::containsKey)

private fun classifierAdapterFor(classId: ClassId, c: ResolutionContext): JavaClass? = c.classes[classId]

private fun findMember(javaClass: JavaClass, name: String): MemberResolutionResult? =
    javaClass.fields.firstOrNull { it.name == name }?.let { MemberResolutionResult.Constant(it.value) }

private fun resolveExternalReference(className: String, memberName: String): MemberResolutionResult? = null

private fun resolveSimpleName(name: String, resolutionContext: ResolutionContext): MemberResolutionResult {
    for (className in resolutionContext.fileContext.imports.staticStarImports) {
        val classId = resolveImportedClassName(className, c = resolutionContext)
        val javaClass = classId?.let { classifierAdapterFor(it, c = resolutionContext) }
        if (javaClass != null) {
            findMember(javaClass, name)?.let { return it }
        }
        resolveExternalReference(className.asString(), name)?.let { return it }
    }
    return MemberResolutionResult.Unresolved
}

private val constantsId = ClassId("sample.Constants")
private val starImportContext = ResolutionContext(
    fileContext = FileContext(JavaImports(listOf(FqName("sample.Constants")))),
    classes = mapOf(constantsId to JavaClass(constantsId, listOf(JavaField("VALUE", 42)))),
)
private val resolvedStaticStarMember = resolveSimpleName("VALUE", starImportContext)
