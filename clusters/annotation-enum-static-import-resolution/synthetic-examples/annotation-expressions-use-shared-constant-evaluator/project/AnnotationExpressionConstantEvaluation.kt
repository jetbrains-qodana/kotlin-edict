private enum class SyntaxType {
    PREFIX_EXPRESSION,
    BINARY_EXPRESSION,
    POLYADIC_EXPRESSION,
    PARENTH_EXPRESSION,
    TYPE_CAST_EXPRESSION,
}

private class JavaLightNode

private class JavaLightTree {
    fun getType(node: JavaLightNode): SyntaxType = SyntaxType.BINARY_EXPRESSION
}

private class JavaResolutionContext {
    fun resolveExternalFieldValue(classQualifier: String?, fieldName: String): Any? = null
}

private class ConstantEvaluator(
    tree: JavaLightTree,
    resolutionContext: JavaResolutionContext,
    externalFieldValue: (String?, String) -> Any?,
) {
    fun evaluate(node: JavaLightNode): Any? = null
}

private class JavaLiteralAnnotationArgumentOverAst(val value: Any?)

private fun annotationConstantEvaluator(
    tree: JavaLightTree,
    resolutionContext: JavaResolutionContext,
): ConstantEvaluator = ConstantEvaluator(tree, resolutionContext) { classQualifier, fieldName ->
    with(resolutionContext) { resolveExternalFieldValue(classQualifier, fieldName) }
}

private fun createAnnotationArgumentFromValue(
    valueNode: JavaLightNode,
    tree: JavaLightTree,
    resolutionContext: JavaResolutionContext,
): JavaLiteralAnnotationArgumentOverAst = when (tree.getType(valueNode)) {
    SyntaxType.PREFIX_EXPRESSION, SyntaxType.BINARY_EXPRESSION,
    SyntaxType.POLYADIC_EXPRESSION, SyntaxType.PARENTH_EXPRESSION,
    SyntaxType.TYPE_CAST_EXPRESSION -> {
        val value = annotationConstantEvaluator(tree, resolutionContext).evaluate(valueNode)
        JavaLiteralAnnotationArgumentOverAst(value)
    }
}