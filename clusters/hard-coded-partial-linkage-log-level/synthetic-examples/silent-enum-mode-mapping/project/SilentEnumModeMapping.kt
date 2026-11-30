private enum class RequestedMode { DEFAULT, SILENT }
private enum class PartialLinkageLogLevel {
    SILENT, ERROR;
    companion object {
        val DEFAULT = SILENT
    }
}
private data class PartialLinkageConfig(val logLevel: PartialLinkageLogLevel)

private fun configurationFor(mode: RequestedMode): PartialLinkageConfig = when (mode) {
    RequestedMode.DEFAULT -> PartialLinkageConfig(PartialLinkageLogLevel.DEFAULT)
    RequestedMode.SILENT -> PartialLinkageConfig(PartialLinkageLogLevel.SILENT)
}
