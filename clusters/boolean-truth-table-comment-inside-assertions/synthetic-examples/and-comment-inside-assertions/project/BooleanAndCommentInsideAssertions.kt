package samples.misc

import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BooleanAndCommentInsideAssertions {
    fun and() {
        assertTrue(true and true)
        assertFalse(false and false)

        // And checks if both operands are true
        assertFalse(true and false)
    }
}
