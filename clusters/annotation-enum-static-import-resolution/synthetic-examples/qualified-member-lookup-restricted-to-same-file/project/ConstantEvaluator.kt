private data class ClassId(
    val packageName: String,
    val relativeName: String,
)

private class JavaClass(
    val classId: ClassId,
    val fields: Map<String, Int>,
    val innerClasses: Map<String, JavaClass> = emptyMap(),
)

private class ResolutionContext(
    val packageName: String,
    val sameFileTopLevelClasses: Map<String, JavaClass>,
    val allClasses: Map<ClassId, JavaClass>,
    val externalConstants: Map<Pair<ClassId, String>, Int>,
)

private class ConstantEvaluator(private val resolutionContext: ResolutionContext) {
    fun resolveQualifiedMember(className: String, fieldName: String): Int? {
        val resolvedClassId = resolve(className)
        findSameFileClass(resolvedClassId)?.let { return it.fields[fieldName] }
        return resolvedClassId?.let { resolutionContext.externalConstants[it to fieldName] }
    }

    private fun resolve(className: String): ClassId? =
        resolutionContext.allClasses.keys.firstOrNull {
            it.relativeName == className || "${it.packageName}.${it.relativeName}" == className
        }

    private fun findSameFileClass(classId: ClassId?): JavaClass? {
        if (classId == null || classId.packageName != resolutionContext.packageName) return null

        val segments = classId.relativeName.split('.')
        var result = resolutionContext.sameFileTopLevelClasses[segments.first()] ?: return null
        for (segment in segments.drop(1)) {
            result = result.innerClasses[segment] ?: return null
        }
        return result
    }
}
