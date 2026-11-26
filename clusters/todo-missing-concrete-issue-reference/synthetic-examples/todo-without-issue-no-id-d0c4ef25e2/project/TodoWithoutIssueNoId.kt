private const val NO_ID: Int = -1

private val ignoredTokensId: HashSet<Int> = hashSetOf(
    NO_ID, // TODO: preserved for safety but should be removed in future because `NO_ID` should never occur during kotlin files parsing
)
