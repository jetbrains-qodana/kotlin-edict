package samples.misc

import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BooleanOrCommentBeforeTruthTable {
    fun or() {
        // `or` checks if any of the operands is true
        assertFalse(false or false)
        assertTrue(false or true)
        assertTrue(true or false)
        assertTrue(true or true)
    }
}
