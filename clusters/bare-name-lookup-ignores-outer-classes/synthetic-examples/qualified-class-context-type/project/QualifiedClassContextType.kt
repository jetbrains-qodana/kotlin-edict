class Model {
    class JavaClass(
        val outerClass: JavaClass?,
        val fields: Map<String, Any>,
    )
}

class ConstantEvaluator(private val containingClass: Model.JavaClass?) {
    private fun resolveFieldValue(javaClass: Model.JavaClass, name: String): Any? = javaClass.fields[name]

    fun evaluateBareName(name: String): Any? {
        val localValue = containingClass?.let { resolveFieldValue(it, name) }
        if (localValue != null) return localValue
        return null
    }
}