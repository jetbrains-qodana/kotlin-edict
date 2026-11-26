inline fun <reified T : Throwable> assertFailsWith(block: () -> Unit) {}
fun assertTrue(value: Boolean) {}

fun or() {
    // Unlike `||`, `or` always evaluates both operands
    assertFailsWith<IllegalStateException> { true or error("Right operand evaluated") }
    assertTrue(true || error("Right operand evaluated"))
}
