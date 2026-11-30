@Deprecated("Use the new header")
private fun legacyHeader(): String = "v1"

// Use the legacy header because protocol v1 readers reject the replacement.
// KT-12345
@Suppress("DEPRECATION")
private fun encodeHeaderForV1(): String = legacyHeader()
