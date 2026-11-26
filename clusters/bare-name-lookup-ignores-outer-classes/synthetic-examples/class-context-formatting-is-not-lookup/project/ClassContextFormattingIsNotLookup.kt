class JavaClass(
    val outerClass: JavaClass?,
    val displayName: String,
)

class LabelRenderer(private val containingClass: JavaClass?) {
    fun renderLabel(prefix: String): String? {
        val localValue = containingClass?.let { "$prefix: ${it.displayName}" }
        if (localValue != null) return localValue
        return null
    }
}