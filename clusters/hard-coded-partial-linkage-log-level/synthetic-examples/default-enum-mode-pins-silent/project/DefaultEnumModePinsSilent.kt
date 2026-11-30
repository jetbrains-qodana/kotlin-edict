private enum class RequestedMode { DEFAULT, ERROR }
private enum class PartialLinkageLogLevel { SILENT, ERROR }
private data class PartialLinkageConfig(val logLevel: PartialLinkageLogLevel)

private fun configurationFor(mode: RequestedMode): PartialLinkageConfig = when (mode) {
    RequestedMode.DEFAULT -> PartialLinkageConfig(PartialLinkageLogLevel.SILENT)
    RequestedMode.ERROR -> PartialLinkageConfig(PartialLinkageLogLevel.ERROR)
}
