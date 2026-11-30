private open class ManifestWriter(val header: String)

@Deprecated("Use the structured header instead")
private fun legacyHeader(): String = "format=1"

@Suppress("DEPRECATION")
private class VersionOneManifestWriter : ManifestWriter(
    // Preserve compatibility with version 1 readers that cannot parse the structured header.
    header = legacyHeader(),
)
