private data class FqName(private val value: String) {
    fun asString(): String = value
}

private data class ClassId(val fqName: String)
private data class JavaClass(val classId: ClassId, val fields: Map<String, Int>)
private data class ResolutionContext(
    val staticSingleImports: Map<String, FqName>,
    val importedClasses: Set<ClassId>,
    val localClasses: Map<String, JavaClass>,
    val externalFields: Map<Pair<ClassId, String>, Int>,
)

private fun getStaticImport(simpleName: String, c: ResolutionContext): FqName? =
    c.staticSingleImports[simpleName]

private fun resolveImportedClassName(name: FqName, c: ResolutionContext): ClassId? =
    ClassId(name.asString()).takeIf(c.importedClasses::contains)

private fun findLocalClass(name: String, c: ResolutionContext): JavaClass? = c.localClasses[name]

private fun resolveFieldValue(javaClass: JavaClass, fieldName: String): Int? = javaClass.fields[fieldName]

private fun resolveExternalReference(
    classId: ClassId?,
    fieldName: String,
    c: ResolutionContext,
): Int? = classId?.let { c.externalFields[it to fieldName] }

private fun evaluateReferenceExpression(refText: String, resolutionContext: ResolutionContext): Any? {
    val lastDot = refText.lastIndexOf('.')

    val className: String
    val fieldName: String
    val classId: ClassId?
    if (lastDot < 0) {
        val staticImportFqn = getStaticImport(refText, c = resolutionContext)?.asString()
        val importDot = staticImportFqn?.lastIndexOf('.') ?: -1
        if (staticImportFqn == null || importDot < 0) return null

        className = staticImportFqn.substring(0, importDot)
        fieldName = staticImportFqn.substring(importDot + 1)
        classId = resolveImportedClassName(FqName(className), c = resolutionContext)
    } else {
        className = refText.substring(0, lastDot)
        fieldName = refText.substring(lastDot + 1)
        classId = null
    }

    val targetClass = findLocalClass(className, c = resolutionContext)
    if (targetClass != null) return resolveFieldValue(targetClass, fieldName)

    return resolveExternalReference(classId, fieldName, resolutionContext)
}

private val importedConstantsId = ClassId("foo.bar.Constants")
private val importedQualifierContext = ResolutionContext(
    staticSingleImports = mapOf("CONST" to FqName("foo.bar.Constants.CONST")),
    importedClasses = setOf(importedConstantsId),
    localClasses = emptyMap(),
    externalFields = mapOf((importedConstantsId to "CONST") to 42),
)
private val importedConstant = evaluateReferenceExpression("CONST", importedQualifierContext)
