import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CompleteTruthTableOutOfOrder {
    fun orSample() {
        assertTrue(true or false)
        assertFalse(false or false)
        assertTrue(false or true)
        assertTrue(true or true)
    }
}