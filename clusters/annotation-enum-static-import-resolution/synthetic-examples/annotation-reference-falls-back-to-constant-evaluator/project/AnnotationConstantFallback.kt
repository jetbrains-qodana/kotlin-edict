sealed interface JavaAnnotationArgument

data class JavaLiteralAnnotationArgument(val value: Any) : JavaAnnotationArgument

data class JavaReference(
    val qualifier: String,
    val fieldName: String,
    val staticFinalValue: Any?,
)

data class JavaEnumValueAnnotationArgument(
    val reference: JavaReference,
) : JavaAnnotationArgument {
    val enumClassId: String = reference.qualifier
    val entryName: String = reference.fieldName
}

class JavaResolutionContext(val constValues: Map<Pair<String, String>, Any>)

private fun resolveConstFieldValue(classId: String, fieldName: String, context: JavaResolutionContext): Any? =
    context.constValues[classId to fieldName]

class ConstantEvaluator {
    fun evaluate(reference: JavaReference): Any? = reference.staticFinalValue
}

fun createAnnotationArgumentFromValue(
    reference: JavaReference,
    resolutionContext: JavaResolutionContext,
): JavaAnnotationArgument {
    val enumArg = JavaEnumValueAnnotationArgument(reference)
    val classId = enumArg.enumClassId
    val constValue = if (classId.isNotEmpty()) {
        resolveConstFieldValue(classId, enumArg.entryName, resolutionContext)
    } else null
    val value = constValue ?: ConstantEvaluator().evaluate(reference)
    return if (value != null) JavaLiteralAnnotationArgument(value) else enumArg
}

fun javaStaticFinalAnnotationArgument(): JavaAnnotationArgument =
    createAnnotationArgumentFromValue(
        JavaReference("Constants", "PORT", staticFinalValue = 8080),
        JavaResolutionContext(constValues = emptyMap()),
    )