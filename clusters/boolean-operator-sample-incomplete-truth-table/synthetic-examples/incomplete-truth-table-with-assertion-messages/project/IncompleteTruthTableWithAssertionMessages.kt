import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IncompleteTruthTableWithAssertionMessages {
    fun andSample() {
        assertTrue(true and true, "true/true")
        assertFalse(false and false, "false/false")
        assertFalse(true and false, "true/false")
    }
}