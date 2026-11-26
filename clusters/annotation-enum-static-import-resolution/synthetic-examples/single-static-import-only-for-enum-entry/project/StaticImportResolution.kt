data class FqName(private val value: String) {
    fun asString(): String = value
}

class JavaImports(
    val staticSingleImports: Map<String, FqName>,
    val staticStarImports: List<FqName>,
)

class JavaResolutionContext(val imports: JavaImports)

class JavaEnumValueAnnotationArgumentOverAst(
    private val referenceText: String,
    private val resolutionContext: JavaResolutionContext,
) {
    private val staticImportResolution: Pair<String, String>? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val text = referenceText
        if (text.contains('.')) return@lazy null
        val importedFqn = getStaticImport(text, resolutionContext) ?: return@lazy null
        val fqnStr = importedFqn.asString()
        val lastDot = fqnStr.lastIndexOf('.')
        if (lastDot < 0) return@lazy null
        fqnStr.substring(0, lastDot) to fqnStr.substring(lastDot + 1)
    }

    fun resolve(): Pair<String, String>? = staticImportResolution
}

private fun getStaticImport(simpleName: String, c: JavaResolutionContext): FqName? =
    c.imports.staticSingleImports[simpleName]

fun resolveStarImportedEnumEntry(): Pair<String, String>? {
    val imports = JavaImports(
        staticSingleImports = emptyMap(),
        staticStarImports = listOf(FqName("example.KotlinDtoMapping")),
    )
    return JavaEnumValueAnnotationArgumentOverAst("ID", JavaResolutionContext(imports)).resolve()
}