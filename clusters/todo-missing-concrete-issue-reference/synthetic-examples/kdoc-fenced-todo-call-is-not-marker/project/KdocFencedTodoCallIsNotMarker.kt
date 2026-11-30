/**
 * Example override for a downstream implementation:
 * ```kotlin
 * val provider = object : ValueProvider {
 *     override fun value(): String =
 *         TODO("supply the application-specific value")
 * }
 * ```
 */
interface ValueProvider {
    fun value(): String
}
