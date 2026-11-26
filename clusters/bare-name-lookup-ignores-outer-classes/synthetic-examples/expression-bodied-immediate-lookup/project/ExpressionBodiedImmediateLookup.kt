class JavaClass(
    val outerClass: JavaClass?,
    val fields: Map<String, Any>,
)

class ConstantEvaluator(private val containingClass: JavaClass?) {
    private fun resolveFieldValue(javaClass: JavaClass, name: String): Any? = javaClass.fields[name]

    fun evaluateBareName(name: String): Any? =
        containingClass?.let { resolveFieldValue(it, name) }
}