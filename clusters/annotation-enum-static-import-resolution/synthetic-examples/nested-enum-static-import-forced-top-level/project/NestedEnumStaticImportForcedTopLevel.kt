package test

class Ann {
    enum class Scope { VALUE }
}

private data class FqName(val value: String) {
    fun asString(): String = value
}

private data class ClassId(val packageFqName: FqName, val relativeClassName: FqName) {
    companion object {
        fun topLevel(fqName: FqName): ClassId {
            val lastDot = fqName.value.lastIndexOf('.')
            val packageName = if (lastDot < 0) "" else fqName.value.substring(0, lastDot)
            val className = fqName.value.substring(lastDot + 1)
            return ClassId(FqName(packageName), FqName(className))
        }
    }
}

private data class ResolutionContext(
    val staticSingleImports: Map<String, FqName>,
    val resolvedClasses: Map<String, ClassId>,
    val packageFqName: FqName,
)

private fun getStaticImport(simpleName: String, c: ResolutionContext): FqName? =
    c.staticSingleImports[simpleName]

private fun getSimpleImport(simpleName: String, c: ResolutionContext): FqName? = null

private fun resolve(className: String, c: ResolutionContext): ClassId? = c.resolvedClasses[className]

private class JavaEnumValueAnnotationArgumentOverAst(
    private val referenceText: String,
    private val resolutionContext: ResolutionContext,
) {
    private val staticImportResolution: Pair<String, String>?
        get() {
            val importedFqn = getStaticImport(referenceText, c = resolutionContext) ?: return null
            val fqnText = importedFqn.asString()
            val lastDot = fqnText.lastIndexOf('.')
            if (lastDot < 0) return null
            return fqnText.substring(0, lastDot) to fqnText.substring(lastDot + 1)
        }

    private val className: String?
        get() {
            val lastDot = referenceText.lastIndexOf('.')
            if (lastDot >= 0) return referenceText.substring(0, lastDot)
            return staticImportResolution?.first
        }

    val enumClassId: ClassId?
        get() {
            val className = className ?: return null

            val imported = getSimpleImport(className, c = resolutionContext)
            if (imported != null) return ClassId.topLevel(imported)

            resolve(className, c = resolutionContext)?.let { return it }

            if (className.contains('.')) {
                return ClassId.topLevel(FqName(className))
            }

            val packageFqName = resolutionContext.packageFqName
            return ClassId.topLevel(FqName("${packageFqName.asString()}.$className"))
        }
}

private val staticImportContext = ResolutionContext(
    staticSingleImports = mapOf("VALUE" to FqName("test.Ann.Scope.VALUE")),
    resolvedClasses = emptyMap(),
    packageFqName = FqName("test"),
)
private val wrongTopLevelEnumId =
    JavaEnumValueAnnotationArgumentOverAst("VALUE", staticImportContext).enumClassId
