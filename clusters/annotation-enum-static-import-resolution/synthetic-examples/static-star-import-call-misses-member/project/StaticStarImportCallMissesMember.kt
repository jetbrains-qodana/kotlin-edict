private class FqName(private val value: String) {
    fun asString(): String = value
}

private data class JavaImports(
    val staticSingleImports: Map<String, FqName>,
    val staticStarImports: List<FqName>,
)

private data class ResolutionContext(val imports: JavaImports)

private data class LightNode(val text: String)

private class Tree {
    fun getText(node: LightNode): CharSequence = node.text
}

private fun getStaticImport(simpleName: String, c: ResolutionContext): FqName? =
    c.imports.staticSingleImports[simpleName]

private fun resolveExternalReference(fieldName: String): String? = null

private class ConstantEvaluator(
    private val tree: Tree,
    private val resolutionContext: ResolutionContext,
) {
    fun evaluateReferenceExpression(node: LightNode): Any? {
        val refText = tree.getText(node).toString()
        if ('.' !in refText) {
            val staticImportFqn = getStaticImport(refText, c = resolutionContext)?.asString()
            return staticImportFqn ?: resolveExternalReference(refText)
        }
        return null
    }
}

private val starImportContext = ResolutionContext(
    JavaImports(
        staticSingleImports = emptyMap(),
        staticStarImports = listOf(FqName("sample.Constants")),
    ),
)

private val unresolvedStarImportedValue =
    ConstantEvaluator(Tree(), starImportContext).evaluateReferenceExpression(LightNode("VALUE"))
