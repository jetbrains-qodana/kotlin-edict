private sealed interface AnnotationParameterValue
private object NullValue : AnnotationParameterValue
private class LiteralValue(private val source: String) : AnnotationParameterValue {
    fun text(): String = source
}

private interface KdAnnotationArgumentValue
private data class Const(val value: KdConstExpression) : KdAnnotationArgumentValue
private interface KdConstValue
private object Null : KdConstValue
private data class KdExpression(val text: String, val links: List<String>)
private data class KdConstExpression(val value: KdConstValue, val expression: KdExpression?)

private fun AnnotationParameterValue.toKdAnnotationArgumentValue(): KdAnnotationArgumentValue = when (this) {
    is NullValue -> Const(KdConstExpression(Null, expression = null))
    // TODO KT-91717 new annotation const values: [UInt], [Chat], [Byte] and so on
    is LiteralValue -> Const(KdConstExpression(Null, expression = KdExpression(text(), emptyList())))
}
