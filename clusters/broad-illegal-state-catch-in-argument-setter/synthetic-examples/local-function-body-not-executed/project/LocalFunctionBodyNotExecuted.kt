package example

fun normalize(raw: String): String = raw.trim()

fun prepare(raw: String): String {
    var result = raw
    try {
        fun deferredConversion(): Int = raw.trim().toInt()
        result = normalize(raw)
    } catch (_: IllegalStateException) {
        result = raw
    }
    return result
}
