import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IncompleteCanonicalPrefixTruthTable {
    fun xorSample() {
        assertFalse(false xor false)
        assertTrue(false xor true)
        assertTrue(true xor false)
    }
}