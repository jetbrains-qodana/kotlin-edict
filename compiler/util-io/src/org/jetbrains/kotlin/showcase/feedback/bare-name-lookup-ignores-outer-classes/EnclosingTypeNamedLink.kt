package org.jetbrains.kotlin.showcase.feedback.bareNameLookupIgnoresOuterClasses

class JavaClass(
    val enclosingType: JavaClass?,
    val fields: Map<String, Any>,
)

class ConstantEvaluator(private val containingClass: JavaClass?) {
    private fun resolveFieldValue(javaClass: JavaClass, name: String): Any? = javaClass.fields[name]

    fun evaluateBareName(name: String): Any? {
        val localValue = containingClass?.let { resolveFieldValue(it, name) }
        if (localValue != null) return localValue
        return null
    }
}