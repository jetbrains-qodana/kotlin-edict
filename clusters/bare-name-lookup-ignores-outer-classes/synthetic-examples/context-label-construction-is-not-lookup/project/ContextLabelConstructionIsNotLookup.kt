class JavaClass(val outerClass: JavaClass?)

data class DisplayLabel(
    val javaClass: JavaClass,
    val prefix: String,
)

class LabelFactory(private val containingClass: JavaClass?) {
    fun createLabel(prefix: String): DisplayLabel? {
        val localValue = containingClass?.let { DisplayLabel(it, prefix) }
        if (localValue != null) return localValue
        return null
    }
}
