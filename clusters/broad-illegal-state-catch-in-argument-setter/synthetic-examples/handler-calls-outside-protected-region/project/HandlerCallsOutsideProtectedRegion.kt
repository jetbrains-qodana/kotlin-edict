package example

fun readValue(raw: String): Int = raw.toInt()
fun recordFailure(message: String) = Unit
fun defaultValue(): Int = 0

fun convert(raw: String): Int {
    return try {
        readValue(raw)
    } catch (_: IllegalStateException) {
        recordFailure("conversion failed")
        defaultValue()
    }
}
