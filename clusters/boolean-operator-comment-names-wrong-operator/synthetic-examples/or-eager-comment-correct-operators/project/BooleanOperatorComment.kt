fun or() {
    // Unlike `||`, `or` always evaluates both operands
    runCatching { true or error("Right operand evaluated") }
    true || error("Right operand evaluated")
}
