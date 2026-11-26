package samples.misc

import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BooleanAndCommentBeforeTruthTable {
    fun and() {
        // `and` checks if both operands are true
        assertFalse(false and false)
        assertFalse(false and true)
        assertFalse(true and false)
        assertTrue(true and true)
    }
}
