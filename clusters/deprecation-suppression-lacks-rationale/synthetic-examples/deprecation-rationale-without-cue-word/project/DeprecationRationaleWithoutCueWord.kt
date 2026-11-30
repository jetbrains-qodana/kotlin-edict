@Deprecated("Use the new header")
private fun legacyHeader(): String = "v1"

@Suppress("DEPRECATION") // Protocol v1 clients only understand the legacy header.
private fun encodeHeaderForV1(): String = legacyHeader()
