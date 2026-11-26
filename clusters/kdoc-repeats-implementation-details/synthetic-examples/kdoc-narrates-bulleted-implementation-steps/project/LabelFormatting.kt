/**
 * Builds a display label by following each local formatting step:
 * - [raw] is trimmed and stored in [trimmed].
 * - [trimmed] is converted to lowercase and stored in [normalized].
 * - [prefix] is concatenated with [normalized] and stored in [prefixed].
 * - [suffix] is concatenated with [prefixed] and stored in [result].
 * - [result] is returned after all local transformations have completed.
 * Each bullet mirrors one statement in the implementation without adding an externally observable constraint or rationale.
 */
fun formatLabel(raw: String, prefix: String, suffix: String): String {
    val trimmed = raw.trim()
    val normalized = trimmed.lowercase()
    val prefixed = prefix + normalized
    val result = prefixed + suffix
    return result
}
