class JavaClass(val outerClass: JavaClass?)

class NameNormalizer(private val containingClass: JavaClass?) {
    fun normalizeName(name: String): String? {
        val localValue = containingClass?.let { name.trim() }
        if (localValue != null) return localValue
        return null
    }
}