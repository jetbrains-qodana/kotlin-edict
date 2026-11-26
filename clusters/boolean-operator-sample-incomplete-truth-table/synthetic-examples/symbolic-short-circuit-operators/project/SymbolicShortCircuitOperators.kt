import kotlin.test.assertFalse

class SymbolicShortCircuitOperators {
    fun andSample() {
        assertFalse(false && false)
        assertFalse(false && true)
        assertFalse(true && false)
    }
}