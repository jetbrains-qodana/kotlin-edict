import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BooleanAndIncompleteTruthTable {
    fun andSample() {
        assertTrue(true and true)
        assertFalse(false and false)
        assertFalse(true and false)
    }
}
