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

private data class StaticClass(
    val classId: ClassId,
    val enumEntries: Set<String>,
    val constants: Map<String, Any>,
)

private class ResolutionContext(val staticStarImports: List<StaticClass>)

private class ConstantEvaluator(private val context: ResolutionContext) {
    fun resolveReference(reference: String): MemberResolutionResult {
        if ('.' in reference) return MemberResolutionResult.Unresolved
        for (importedClass in context.staticStarImports) {
            if (reference in importedClass.enumEntries) {
                return MemberResolutionResult.EnumEntry(importedClass.classId, reference)
            }
            importedClass.constants[reference]?.let { return MemberResolutionResult.Constant(it) }
        }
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
