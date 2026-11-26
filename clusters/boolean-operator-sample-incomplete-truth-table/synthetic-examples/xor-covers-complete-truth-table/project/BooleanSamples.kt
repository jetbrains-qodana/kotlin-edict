package samples.misc

import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BooleanSamples {
    fun xor() {
        // `xor` checks if operands are different
        assertFalse(false xor false)
        assertTrue(false xor true)
        assertTrue(true xor false)
        assertFalse(true xor true)
    }
}
