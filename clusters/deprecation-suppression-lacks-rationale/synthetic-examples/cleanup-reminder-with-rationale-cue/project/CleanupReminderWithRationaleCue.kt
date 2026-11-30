@Deprecated("Use the new header")
private fun legacyHeader(): String = "v1"

@Suppress("DEPRECATION") // TODO: Check whether this suppression is still needed.
private fun encodeHeader(): String = legacyHeader()
