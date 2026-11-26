class JavaClass(val outerClass: JavaClass?)

class CallbackLookup(
    private val containingClass: JavaClass,
    private val lookup: ((JavaClass, String) -> Any?)?,
) {
    fun evaluateBareName(name: String): Any? {
        val localValue = lookup?.let { it(containingClass, name) }
        if (localValue != null) return localValue
        return null
    }
}