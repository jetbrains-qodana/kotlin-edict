package samples.misc

class BooleanHelperCallsNotAssertions {
    private fun record(value: Boolean) = Unit

    fun collect() {
        record(false || true)

        // Continue collecting the remaining combinations
        record(true || false)
    }
}
