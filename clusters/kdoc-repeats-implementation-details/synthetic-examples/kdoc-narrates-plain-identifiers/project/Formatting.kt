/**
 * First, trimmed is taken from input after surrounding whitespace is removed.
 * Prefix is then placed before trimmed and suffix is placed after it.
 * The three pieces are joined to create result in that same order.
 * Finally, result is returned to the caller without any further change.
 * These sentences follow every local step in the body one by one.
 */
fun format(input: String, prefix: String, suffix: String): String {
    val trimmed = input.trim()
    val result = prefix + trimmed + suffix
    return result
}
