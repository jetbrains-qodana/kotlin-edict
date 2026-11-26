import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BooleanAndCompleteTruthTable {
    fun andSample() {
        assertFalse(false and false)
        assertFalse(false and true)
        assertFalse(true and false)
        assertTrue(true and true)
    }
}
