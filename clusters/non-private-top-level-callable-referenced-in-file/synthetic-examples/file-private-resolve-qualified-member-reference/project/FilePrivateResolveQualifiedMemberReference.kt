class JavaResolutionContext

data class StaticMemberReference(
    val qualifier: String,
    val memberName: String,
)

private fun resolveQualifiedMemberReference(referenceParts: List<String>, resolutionContext: JavaResolutionContext): StaticMemberReference {
    val qualifierParts = referenceParts.dropLast(1)
    val qualifier = qualifierParts.joinToString(".")
    return StaticMemberReference(qualifier, referenceParts.last())
}

private class ConstantEvaluator(private val resolutionContext: JavaResolutionContext) {
    fun resolveReference(nameParts: List<String>): StaticMemberReference =
        resolveQualifiedMemberReference(nameParts, resolutionContext)
}