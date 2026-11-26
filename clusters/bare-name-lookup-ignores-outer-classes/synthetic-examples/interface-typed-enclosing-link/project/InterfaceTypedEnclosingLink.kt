interface JavaClass {
    val outerClass: JavaClass?
    val fields: Map<String, Any>
}

class JavaClassImpl(
    override val outerClass: JavaClass?,
    override val fields: Map<String, Any>,
) : JavaClass

class ConstantEvaluator(private val containingClass: JavaClassImpl?) {
    private fun resolveFieldValue(javaClass: JavaClass, name: String): Any? = javaClass.fields[name]

    fun evaluateBareName(name: String): Any? {
        val localValue = containingClass?.let { resolveFieldValue(it, name) }
        if (localValue != null) return localValue
        return null
    }
}