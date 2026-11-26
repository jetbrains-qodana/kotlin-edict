data class ReferenceNode(val qualifier: String, val memberName: String)

data class ResolutionContext(
    val localConstants: Map<Pair<String, String>, Any>,
    val externalConstants: Map<Pair<String, String>, Any>,
)

sealed interface AnnotationArgument {
    data class Literal(val value: Any) : AnnotationArgument
    data class EnumValue(val qualifier: String, val entryName: String) : AnnotationArgument
}

class ConstantEvaluator(
    private val context: ResolutionContext,
    private val resolveExternalReference: (String, String) -> Any?,
) {
    fun evaluate(node: ReferenceNode): Any? =
        context.localConstants[node.qualifier to node.memberName]
            ?: resolveExternalReference(node.qualifier, node.memberName)
}

fun createAnnotationArgumentFromReference(
    valueNode: ReferenceNode,
    context: ResolutionContext,
): AnnotationArgument {
    val constValue = context.localConstants[valueNode.qualifier to valueNode.memberName]
    val value = constValue ?: ConstantEvaluator(context) { _, _ -> null }
        .evaluate(valueNode)
    return if (value != null) {
        AnnotationArgument.Literal(value)
    } else {
        AnnotationArgument.EnumValue(valueNode.qualifier, valueNode.memberName)
    }
}

fun integerMaxValueAnnotationArgument(): AnnotationArgument {
    val context = ResolutionContext(
        localConstants = emptyMap(),
        externalConstants = mapOf(("java.lang.Integer" to "MAX_VALUE") to Int.MAX_VALUE),
    )
    return createAnnotationArgumentFromReference(
        ReferenceNode("java.lang.Integer", "MAX_VALUE"),
        context,
    )
}
