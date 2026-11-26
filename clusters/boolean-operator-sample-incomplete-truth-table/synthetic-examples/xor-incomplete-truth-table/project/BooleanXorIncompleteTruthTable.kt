import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BooleanXorIncompleteTruthTable {
    fun xorSample() {
        assertFalse(true xor true)
        assertFalse(false xor false)
        assertTrue(true xor false)
    }
}
