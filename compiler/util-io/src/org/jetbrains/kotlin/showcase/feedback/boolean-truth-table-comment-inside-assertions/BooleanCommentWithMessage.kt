package samples.misc

private fun assertTrue(actual: Boolean, message: String) {
    if (!actual) throw AssertionError(message)
}

class BooleanCommentWithMessage {
    fun or() {
        assertTrue(false || true, "first row")

        // `or` checks if either operand is true
        assertTrue(true || false, "second row")
    }
}
