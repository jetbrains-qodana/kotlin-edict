/**
 * First passes the original value to [before], then applies [transform] to it.
 * Finally passes the updated value to [after].
 */
fun <T> transformWithCallbacks(
    originalValue: T,
    before: (T) -> Unit,
    transform: (T) -> T,
    after: (T) -> Unit,
): T {
    val original = originalValue
    before(original)
    val updated = transform(original)
    after(updated)
    return updated
}
