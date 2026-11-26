class JavaResolutionContext

data class StaticMemberReference(
    val qualifier: String,
    val memberName: String,
)

internal fun resolveStaticMemberReference(referenceParts: List<String>, resolutionContext: JavaResolutionContext): StaticMemberReference? {
    if (referenceParts.isEmpty()) return null
    val qualifier = referenceParts.dropLast(1).joinToString(".")
    return StaticMemberReference(qualifier, referenceParts.last())
}

private class ConstantEvaluator(private val resolutionContext: JavaResolutionContext) {
    fun resolveReference(nameParts: List<String>): StaticMemberReference? =
        resolveStaticMemberReference(nameParts, resolutionContext)

    private fun resolveSimpleName(name: String): StaticMemberReference? =
        resolveStaticMemberReference(listOf(name), resolutionContext)
}