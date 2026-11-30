@Deprecated("Use the new timestamp formatter")
private fun legacyTimestamp(): String = "00:00"

private open class StatusRenderer(val statusPrefix: String)

@Suppress("DEPRECATION")
private class LegacyStatusRenderer : StatusRenderer(
    // Keep the status prefix for compatibility with existing log parsers.
    statusPrefix = "ready",
) {
    fun renderTimestamp(): String = legacyTimestamp()
}
