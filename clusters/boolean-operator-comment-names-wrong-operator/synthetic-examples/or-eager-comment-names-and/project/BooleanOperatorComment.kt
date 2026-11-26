fun or() {
    // And always evaluates both operands unlike &&
    runCatching { true or error("Right operand evaluated") }
    true || error("Right operand evaluated")
}
