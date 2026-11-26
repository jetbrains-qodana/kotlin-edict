private enum class SyntaxType {
    PREFIX_EXPRESSION,
    BINARY_EXPRESSION,
    LITERAL_EXPRESSION,
    MINUS,
    PLUS,
}

private data class JavaLightNode(
    val type: SyntaxType,
    val children: List<JavaLightNode> = emptyList(),
    val literal: Any? = null,
)

private class JavaLightTree {
    fun getType(node: JavaLightNode): SyntaxType = node.type
    fun getChildren(node: JavaLightNode): List<JavaLightNode> = node.children
}

private class JavaResolutionContext
private class JavaLiteralAnnotationArgumentOverAst(val value: Any?)

private object JavaLiteralParser {
    fun evaluateLiteral(node: JavaLightNode, tree: JavaLightTree): Any? = node.literal
    fun evaluateNumericBinaryOp(left: Number, operator: SyntaxType, right: Number): Any? = when (operator) {
        SyntaxType.PLUS -> left.toDouble() + right.toDouble()
        else -> null
    }
}

private fun evaluateConstantExpression(node: JavaLightNode, tree: JavaLightTree): Any? {
    when (tree.getType(node)) {
        SyntaxType.PREFIX_EXPRESSION -> {
            val children = tree.getChildren(node)
            val firstChild = children.firstOrNull()
            val operand = children.getOrNull(1)
            if (firstChild != null && tree.getType(firstChild) == SyntaxType.MINUS && operand != null) {
                val value = if (tree.getType(operand) == SyntaxType.LITERAL_EXPRESSION) {
                    JavaLiteralParser.evaluateLiteral(operand, tree)
                } else {
                    evaluateConstantExpression(operand, tree)
                }
                return when (value) {
                    is Int -> -value
                    is Long -> -value
                    is Float -> -value
                    is Double -> -value
                    else -> null
                }
            }
        }
        SyntaxType.BINARY_EXPRESSION -> {
            val children = tree.getChildren(node)
            if (children.size < 3) return null
            val left = evaluateConstantExpression(children[0], tree) ?: return null
            val operator = tree.getType(children[1])
            val right = evaluateConstantExpression(children[2], tree) ?: return null
            return if (left is Number && right is Number) {
                JavaLiteralParser.evaluateNumericBinaryOp(left, operator, right)
            } else null
        }
        SyntaxType.LITERAL_EXPRESSION -> return JavaLiteralParser.evaluateLiteral(node, tree)
        else -> Unit
    }
    return null
}

private fun createAnnotationArgumentFromValue(
    valueNode: JavaLightNode,
    tree: JavaLightTree,
    resolutionContext: JavaResolutionContext,
): Any? = when (tree.getType(valueNode)) {
    SyntaxType.PREFIX_EXPRESSION, SyntaxType.BINARY_EXPRESSION -> {
        val value = evaluateConstantExpression(valueNode, tree)
        JavaLiteralAnnotationArgumentOverAst(value)
    }
    else -> null
}