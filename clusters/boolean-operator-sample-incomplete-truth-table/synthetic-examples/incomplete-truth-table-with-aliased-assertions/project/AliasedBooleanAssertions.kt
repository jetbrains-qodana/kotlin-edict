import kotlin.test.assertFalse as verifyFalse
import kotlin.test.assertTrue as verifyTrue

class AliasedBooleanAssertions {
    fun xorSample() {
        verifyFalse(false xor false)
        verifyTrue(false xor true)
        verifyTrue(true xor false)
    }
}
