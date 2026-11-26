class JavaClass<T>(
    val outerClass: JavaClass<T>?,
    val fields: Map<String, T>,
)

class ConstantEvaluator<T>(private val containingClass: JavaClass<T>?) {
    private fun resolveFieldValue(javaClass: JavaClass<T>, name: String): T? = javaClass.fields[name]

    fun evaluateBareName(name: String): T? {
        val localValue = containingClass?.let { resolveFieldValue(it, name) }
        if (localValue != null) return localValue
        return null
    }
}