import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BooleanOrCompleteTruthTable {
    fun orSample() {
        assertFalse(false or false)
        assertTrue(false or true)
        assertTrue(true or false)
        assertTrue(true or true)
    }
}
