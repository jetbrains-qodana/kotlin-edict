typealias SyntaxId = Int

object BasicSyntaxElementTypeIds {
    const val NO_ID: SyntaxId = -1
}

class AbstractTreeRawFirBuilder {
    companion object {
        val ignoredTokensId: HashSet<SyntaxId> = hashSetOf(
            BasicSyntaxElementTypeIds.NO_ID, // TODO: it should be removed, KT-91283
        )
    }
}
