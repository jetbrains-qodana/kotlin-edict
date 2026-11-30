private enum class RequestedMode { DEFAULT, SILENT }
private enum class PartialLinkageLogLevel {
    SILENT, ERROR;
    companion object {
        val DEFAULT = SILENT
    }
}
private data class PartialLinkageConfig(val logLevel: PartialLinkageLogLevel)

private fun configurationFor(mode: RequestedMode, failOnWarnings: Boolean): PartialLinkageConfig = when {
    mode == RequestedMode.SILENT -> PartialLinkageConfig(PartialLinkageLogLevel.SILENT)
    failOnWarnings -> PartialLinkageConfig(PartialLinkageLogLevel.ERROR)
    else -> PartialLinkageConfig(PartialLinkageLogLevel.DEFAULT)
}
