interface LexicalClass {
    val outerClass: LexicalClass?
    val fields: Map<String, Any>
}

open class ClassBase(
    override val outerClass: LexicalClass?,
    override val fields: Map<String, Any>,
) : LexicalClass

class JavaClass(
    outerClass: LexicalClass?,
    fields: Map<String, Any>,
) : ClassBase(outerClass, fields)

class ConstantEvaluator(private val containingClass: JavaClass?) {
    private fun resolveFieldValue(javaClass: LexicalClass, name: String): Any? = javaClass.fields[name]

    fun evaluateBareName(name: String): Any? {
        val localValue = containingClass?.let { resolveFieldValue(it, name) }
        if (localValue != null) return localValue
        return null
    }
}