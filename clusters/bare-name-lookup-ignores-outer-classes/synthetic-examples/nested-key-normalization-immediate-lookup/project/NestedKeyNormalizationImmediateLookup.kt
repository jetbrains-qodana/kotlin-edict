class Name(private val text: String) {
    fun asString(): String = text
}

class JavaClass(
    val outerClass: JavaClass?,
    val fields: Map<String, Any>,
)

class ConstantEvaluator(private val containingClass: JavaClass?) {
    private fun lookupKey(name: Name): String = name.asString()

    fun evaluateBareName(name: Name): Any? {
        val localValue = containingClass?.let { it.fields[lookupKey(name)] }
        if (localValue != null) return localValue
        return null
    }
}
