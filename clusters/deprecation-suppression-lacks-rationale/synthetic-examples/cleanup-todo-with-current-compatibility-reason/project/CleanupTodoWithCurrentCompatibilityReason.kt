@Deprecated("Use the new header")
private fun legacyHeader(): String = "v1"

// TODO: Remove when protocol v1 is retired; v1 clients cannot read the new header.
@Suppress("DEPRECATION")
private fun encodeHeader(): String = legacyHeader()
