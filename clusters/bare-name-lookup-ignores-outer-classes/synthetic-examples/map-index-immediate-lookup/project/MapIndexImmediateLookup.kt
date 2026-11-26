class JavaClass(
    val outerClass: JavaClass?,
    val fields: Map<String, Any>,
)

class ConstantEvaluator(private val containingClass: JavaClass?) {
    fun evaluateBareName(name: String): Any? {
        val localValue = containingClass?.let { it.fields[name] }
        if (localValue != null) return localValue
        return null
    }
}