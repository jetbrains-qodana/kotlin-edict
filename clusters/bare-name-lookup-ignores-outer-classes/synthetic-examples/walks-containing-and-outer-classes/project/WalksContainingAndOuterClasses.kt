data class ClassId(val value: String)

interface JavaClass {
    val classId: ClassId?
    val outerClass: JavaClass?
    val fields: Map<String, Any>
}

class ConstantEvaluator(private val containingClass: JavaClass?) {
    private fun findMember(javaClass: JavaClass, memberName: String, visited: MutableSet<ClassId>): Any? {
        val classId = javaClass.classId ?: return null
        if (!visited.add(classId)) return null
        return javaClass.fields[memberName]
    }

    fun resolveSimpleName(name: String): Any? {
        val visited = mutableSetOf<ClassId>()
        var currentClass: JavaClass? = containingClass
        while (currentClass != null) {
            findMember(currentClass, name, visited)?.let { return it }
            currentClass = currentClass.outerClass
        }
        return null
    }
}
