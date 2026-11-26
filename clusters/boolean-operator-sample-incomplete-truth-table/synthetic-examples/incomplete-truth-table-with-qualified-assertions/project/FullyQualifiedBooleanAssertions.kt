class FullyQualifiedBooleanAssertions {
    fun andSample() {
        kotlin.test.assertFalse(false and false)
        kotlin.test.assertFalse(false and true)
        kotlin.test.assertFalse(true and false)
    }
}
