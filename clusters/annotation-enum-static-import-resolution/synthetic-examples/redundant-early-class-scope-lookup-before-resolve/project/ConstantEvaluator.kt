private data class ClassId(val name: String)

private class JavaClass(
    val name: String,
    val fields: Map<String, Int>,
)

private class ConstantEvaluator(
    private val sameFileClasses: Map<String, JavaClass>,
    private val staticImports: Map<String, String>,
) {
    fun evaluateReference(refText: String): Int? {
        val lastDot = refText.lastIndexOf('.')

        val className: String
        val fieldName: String
        val classId: ClassId?
        var isStaticImport = false
        if (lastDot < 0) {
            val staticImportFqn = staticImports[refText]
            val importDot = staticImportFqn?.lastIndexOf('.') ?: -1
            if (staticImportFqn == null || importDot < 0) return null

            isStaticImport = true
            className = staticImportFqn.substring(0, importDot)
            fieldName = staticImportFqn.substring(importDot + 1)
            classId = resolveImportedClassName(className)
        } else {
            className = refText.substring(0, lastDot)
            fieldName = refText.substring(lastDot + 1)
            classId = null
        }

        val targetClass = if (classId == null && !isStaticImport && '.' !in className) findClassInScope(className) else null
        if (targetClass != null) {
            return resolveFieldValue(targetClass, fieldName)
        }

        val resolvedClassId = classId ?: resolve(className)
        val resolvedClass = findSameFileClass(resolvedClassId)
        return resolvedClass?.let { resolveFieldValue(it, fieldName) }
    }

    private fun findClassInScope(name: String): JavaClass? = sameFileClasses[name]

    private fun resolve(name: String): ClassId? =
        findClassInScope(name)?.let { ClassId(it.name) }

    private fun resolveImportedClassName(name: String): ClassId? = ClassId(name)

    private fun findSameFileClass(classId: ClassId?): JavaClass? =
        classId?.let { sameFileClasses[it.name] }

    private fun resolveFieldValue(javaClass: JavaClass, fieldName: String): Int? =
        javaClass.fields[fieldName]
}
