sealed interface JavaField {
    data object EnumEntry : JavaField
    data class Constant(val value: Any) : JavaField
    data object NonConstant : JavaField
}

data class JavaClass(val members: Map<String, JavaField>)

data class JavaReference(val qualifier: String?, val memberName: String)

class JavaResolutionContext(
    val staticStarImports: List<String>,
    val classes: Map<String, JavaClass>,
)

sealed interface MemberResolutionResult {
    data class EnumEntry(val enumClassId: String, val entryName: String) : MemberResolutionResult
    data class Constant(val value: Any) : MemberResolutionResult
    data object NonConstantField : MemberResolutionResult
    data class Unresolved(val reference: JavaReference) : MemberResolutionResult
}

class ConstantEvaluator(private val context: JavaResolutionContext) {
    fun resolveReference(reference: JavaReference): MemberResolutionResult {
        val candidates = reference.qualifier?.let(::listOf) ?: context.staticStarImports
        for (className in candidates) {
            val field = context.classes[className]?.members?.get(reference.memberName) ?: continue
            return when (field) {
                JavaField.EnumEntry -> MemberResolutionResult.EnumEntry(className, reference.memberName)
                is JavaField.Constant -> MemberResolutionResult.Constant(field.value)
                JavaField.NonConstant -> MemberResolutionResult.NonConstantField
            }
        }
        return MemberResolutionResult.Unresolved(reference)
    }
}

sealed interface JavaAnnotationArgument

data class JavaEnumValueAnnotationArgument(val classId: String, val entryName: String) : JavaAnnotationArgument

data class JavaLiteralAnnotationArgument(val value: Any) : JavaAnnotationArgument

data class JavaUnknownAnnotationArgument(val reference: JavaReference) : JavaAnnotationArgument

fun createAnnotationArgumentFromValue(
    valueNode: JavaReference,
    resolutionContext: JavaResolutionContext,
): JavaAnnotationArgument =
    when (val resolution = ConstantEvaluator(resolutionContext).resolveReference(valueNode)) {
        is MemberResolutionResult.EnumEntry ->
            JavaEnumValueAnnotationArgument(resolution.enumClassId, resolution.entryName)
        is MemberResolutionResult.Constant -> JavaLiteralAnnotationArgument(resolution.value)
        MemberResolutionResult.NonConstantField -> JavaUnknownAnnotationArgument(valueNode)
        is MemberResolutionResult.Unresolved -> JavaUnknownAnnotationArgument(resolution.reference)
    }

fun staticStarEnumAnnotationArgument(): JavaAnnotationArgument {
    val context = JavaResolutionContext(
        staticStarImports = listOf("example.Color"),
        classes = mapOf("example.Color" to JavaClass(mapOf("BLUE" to JavaField.EnumEntry))),
    )
    return createAnnotationArgumentFromValue(JavaReference(null, "BLUE"), context)
}