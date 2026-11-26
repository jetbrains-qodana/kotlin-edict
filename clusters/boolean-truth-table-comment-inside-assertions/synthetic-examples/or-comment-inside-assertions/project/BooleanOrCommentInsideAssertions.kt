package samples.misc

import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BooleanOrCommentInsideAssertions {
    fun or() {
        assertTrue(true or true)
        assertFalse(false or false)

        // And checks if any of the operands is true
        assertTrue(true or false)
    }
}
