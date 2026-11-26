package example

fun parse(raw: String): Int = raw.toInt()
fun store(value: Int) = Unit

fun parseAndStore(raw: String) {
    try {
        val value = parse(raw)
        store(value)
    } catch (_: IllegalArgumentException) {
        // A different exception contract is intentionally handled here.
    }
}
