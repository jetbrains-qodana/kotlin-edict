private data class FqName(val value: String)

private data class ClassId(val packageName: String, val relativeName: String) {
    companion object {
        fun topLevel(name: FqName): ClassId = ClassId(name.value.substringBeforeLast('.', ""), name.value.substringAfterLast('.'))
    }
}

private data class LightNode(val text: String)

private class LightSyntaxTree {
    fun getText(node: LightNode): CharSequence = node.text
}

private class JavaResolutionContext(
    val resolvedClasses: Map<String, ClassId>,
    val staticImports: Map<String, FqName>,
)

private fun JavaResolutionContext.getStaticImport(name: String): FqName? = staticImports[name]

private fun resolve(name: String, c: JavaResolutionContext): ClassId? = c.resolvedClasses[name]

private class JavaEnumValueAnnotationArgumentOverAst(
    private val refNode: LightNode,
    private val tree: LightSyntaxTree,
    private val resolutionContext: JavaResolutionContext,
) {
    private val staticImportResolution: Pair<String, String>? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val text = tree.getText(refNode).toString()
        if (text.contains('.')) return@lazy null
        val importedFqn = with(resolutionContext) { getStaticImport(text) } ?: return@lazy null
        val fqnString = importedFqn.value
        val lastDot = fqnString.lastIndexOf('.')
        if (lastDot < 0) return@lazy null
        fqnString.substring(0, lastDot) to fqnString.substring(lastDot + 1)
    }

    private val className: String?
        get() {
            val text = tree.getText(refNode).toString()
            val lastDot = text.lastIndexOf('.')
            if (lastDot >= 0) return text.substring(0, lastDot)
            return staticImportResolution?.first
        }

    val enumClassId: ClassId?
        get() {
            val className = className ?: return null

            resolve(className, c = resolutionContext)?.let { return it }

            if (!tree.getText(refNode).contains('.')) return null

            return ClassId.topLevel(FqName(className))
        }
}