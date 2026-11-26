private data class FqName(val value: String)
private data class Name(val value: String)

private data class ClassId(val fqName: String) {
    fun createNestedClassId(name: Name): ClassId = ClassId("$fqName.${name.value}")
}

private data class JavaImports(val staticStarImports: List<FqName>)
private data class FileContext(val imports: JavaImports)
private data class ResolutionContext(
    val fileContext: FileContext,
    val classes: Set<ClassId>,
)

private fun resolveAsClassId(
    outerFqName: FqName,
    fullResolution: Boolean,
    c: ResolutionContext,
): ClassId? = ClassId(outerFqName.value).takeIf { fullResolution && it in c.classes }

private fun classExists(classId: ClassId, fullResolution: Boolean, c: ResolutionContext): Boolean =
    fullResolution && classId in c.classes

private fun resolveFromStaticStarImports(
    simpleName: String,
    fullResolution: Boolean,
    c: ResolutionContext,
): ClassId? {
    var foundClassId: ClassId? = null
    for (outerFqName in c.fileContext.imports.staticStarImports) {
        val outerClassId = resolveAsClassId(outerFqName, fullResolution, c) ?: continue
        val nestedClassId = outerClassId.createNestedClassId(Name(simpleName))
        if (classExists(nestedClassId, fullResolution, c)) {
            if (!fullResolution) return nestedClassId
            if (foundClassId != null && foundClassId != nestedClassId) return null
            foundClassId = nestedClassId
        }
    }
    return foundClassId
}