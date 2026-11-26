class BooleanSamples {
    fun andSample() {
        // `and` checks if both operands are true
        val result = false and true
        check(!result)
    }

    fun orSample() {
        // `or` checks if any of the operands is true
        val result = false or true
        check(result)
    }

    fun xorSample() {
        // `xor` checks if operands are different
        val result = false xor true
        check(result)
    }
}
