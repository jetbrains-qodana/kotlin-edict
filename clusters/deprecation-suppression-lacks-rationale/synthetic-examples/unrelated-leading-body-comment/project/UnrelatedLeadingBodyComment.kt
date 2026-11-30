@Deprecated("Use the structured record encoder")
private fun legacyRecord(name: String): String = "name=$name"

@Suppress("DEPRECATION")
private fun encodeRecord(input: String): String {
    // Trim the name because callers sometimes pass padding.
    val name = input.trim()
    return legacyRecord(name)
}
