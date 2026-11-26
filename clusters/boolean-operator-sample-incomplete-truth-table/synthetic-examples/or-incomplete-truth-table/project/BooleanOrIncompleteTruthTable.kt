import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BooleanOrIncompleteTruthTable {
    fun orSample() {
        assertTrue(true or true)
        assertFalse(false or false)
        assertTrue(true or false)
    }
}
