class JavaClass(
    val superClass: JavaClass?,
    val declaredFields: Map<String, Any>,
)

class DeclaredMemberLookup(private val containingClass: JavaClass?) {
    private fun resolveDeclaredField(javaClass: JavaClass, name: String): Any? = javaClass.declaredFields[name]

    fun findDeclaredField(name: String): Any? {
        val localValue = containingClass?.let { resolveDeclaredField(it, name) }
        if (localValue != null) return localValue
        return null
    }
}