package org.jetbrains.kotlin.showcase.feedback.annotationEnumStaticImportResolution

private data class ClassId(val name: String) {
    companion object {
        fun topLevel(name: String): ClassId = ClassId(name)
    }
}

private class ResolutionContext(
    val staticSingleImports: Map<String, String>,
    val staticStarImports: List<String>,
    val knownClasses: Set<String>,
    val constants: Map<String, Int>,
)

private fun getStaticImport(name: String, context: ResolutionContext): String? =
    context.staticSingleImports[name]

private fun resolveClass(name: String, context: ResolutionContext): ClassId? =
    name.takeIf { it in context.knownClasses }?.let(::ClassId)

private class ConstantEvaluator(private val context: ResolutionContext) {
    fun evaluate(reference: String): Int? {
        context.constants[reference]?.let { return it }
        getStaticImport(reference, context)?.let { context.constants[it]?.let { value -> return value } }
        for (owner in context.staticStarImports) {
            context.constants["$owner.$reference"]?.let { return it }
        }
        return null
    }
}

private class JavaEnumValueAnnotationArgumentOverAst(
    private val refText: String,
    private val resolutionContext: ResolutionContext,
) {
    private val staticImportResolution: Pair<String, String>? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (refText.contains('.')) return@lazy null
        val importedFqn = getStaticImport(refText, resolutionContext) ?: return@lazy null
        val lastDot = importedFqn.lastIndexOf('.')
        if (lastDot < 0) return@lazy null
        importedFqn.substring(0, lastDot) to importedFqn.substring(lastDot + 1)
    }

    private val className: String?
        get() {
            val lastDot = refText.lastIndexOf('.')
            if (lastDot >= 0) return refText.substring(0, lastDot)
            return staticImportResolution?.first
        }

    val enumClassId: ClassId?
        get() {
            val className = className ?: return null
            resolveClass(className, resolutionContext)?.let { return it }
            if (!refText.contains('.')) return null
            return ClassId.topLevel(className)
        }

    val entryName: String
        get() {
            val lastDot = refText.lastIndexOf('.')
            if (lastDot >= 0) return refText.substring(lastDot + 1)
            return staticImportResolution?.second ?: refText
        }
}

private fun createAnnotationArgument(reference: String, context: ResolutionContext): Any {
    val enumArgument = JavaEnumValueAnnotationArgumentOverAst(reference, context)
    return ConstantEvaluator(context).evaluate(reference) ?: enumArgument
}
