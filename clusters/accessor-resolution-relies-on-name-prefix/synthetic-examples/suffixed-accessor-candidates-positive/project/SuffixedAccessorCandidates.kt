private const val GETTER_PREFIX = "<get-"

private class AccessorSignature(val shortName: String)
private class Function
private class AccessorCandidates(
    val getterCandidate: Function?,
    val setterCandidate: Function?,
)

private fun selectAccessor(signature: AccessorSignature, candidates: AccessorCandidates): Function? {
    val isGetter = signature.shortName.startsWith(GETTER_PREFIX)
    return if (isGetter) candidates.getterCandidate else candidates.setterCandidate
}
