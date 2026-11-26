class JavaClassOverAst(
    val outerClass: JavaClassOverAst?,
    val fields: Map<String, Any>,
)

class ConstantEvaluator(private val containingClass: JavaClassOverAst?) {
    private fun resolveFieldValue(javaClass: JavaClassOverAst, name: String): Any? =
        javaClass.fields[name]

    fun evaluateBareName(name: String): Any? {
        val localValue = containingClass?.let { resolveFieldValue(it, name) }
        if (localValue != null) return localValue
        return null
    }
}
