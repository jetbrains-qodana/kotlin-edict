private data class ClassId(val name: String)

private sealed interface MemberResolutionResult {
    data class EnumEntry(val enumClassId: ClassId, val entryName: String) : MemberResolutionResult
    data class Constant(val value: Any) : MemberResolutionResult
    data object NonConstantField : MemberResolutionResult
    data object Unresolved : MemberResolutionResult
}

private sealed interface AnnotationArgument {
    data class EnumValue(val enumClassId: ClassId, val entryName: String) : AnnotationArgument
    data class Literal(val value: Any) : AnnotationArgument
    data object Unknown : AnnotationArgument
}

private data class ExternalClass(
    val classId: ClassId,
    val enumEntries: Set<String>,
    val constants: Map<String, Any>,
    val nonConstantFields: Set<String>,
)

private class ResolutionContext(val classes: Map<String, ExternalClass>)

private class ConstantEvaluator(private val resolutionContext: ResolutionContext) {
    fun resolveReference(reference: String): MemberResolutionResult {
        val lastDot = reference.lastIndexOf('.')
        if (lastDot < 0) return MemberResolutionResult.Unresolved
        val qualifier = reference.substring(0, lastDot)
        val memberName = reference.substring(lastDot + 1)
        val javaClass = resolutionContext.classes[qualifier] ?: return MemberResolutionResult.Unresolved

        if (memberName in javaClass.enumEntries) {
            return MemberResolutionResult.EnumEntry(javaClass.classId, memberName)
        }
        javaClass.constants[memberName]?.let { return MemberResolutionResult.Constant(it) }
        if (memberName in javaClass.nonConstantFields) return MemberResolutionResult.NonConstantField
        return MemberResolutionResult.Unresolved
    }
}

private fun createAnnotationArgumentFromValue(
    valueNode: String,
    resolutionContext: ResolutionContext,
): AnnotationArgument {
    return when (val resolution = ConstantEvaluator(resolutionContext).resolveReference(valueNode)) {
        is MemberResolutionResult.EnumEntry ->
            AnnotationArgument.EnumValue(resolution.enumClassId, resolution.entryName)
        is MemberResolutionResult.Constant -> AnnotationArgument.Literal(resolution.value)
        MemberResolutionResult.NonConstantField -> AnnotationArgument.Unknown
        MemberResolutionResult.Unresolved -> AnnotationArgument.Unknown
    }
}
