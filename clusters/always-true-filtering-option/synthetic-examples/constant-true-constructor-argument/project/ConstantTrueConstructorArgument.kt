package examples.alwaystrue.constantcall

private const val FILTER_MATCHES: Boolean = true

internal class ConstantTrueFilteringOption(
    private val sendWhen: Boolean = true,
    private val predicate: (String) -> Boolean,
) {
    fun accepts(value: String): Boolean = predicate(value) == sendWhen
}

internal fun createConstantTrueFilteringOption(
    predicate: (String) -> Boolean,
): ConstantTrueFilteringOption = ConstantTrueFilteringOption(
    sendWhen = FILTER_MATCHES,
    predicate = predicate,
)