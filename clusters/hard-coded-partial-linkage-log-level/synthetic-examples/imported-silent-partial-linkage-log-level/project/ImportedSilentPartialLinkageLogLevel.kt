import ImportedLogLevels.PartialLinkageLogLevel.SILENT

object ImportedLogLevels {
    enum class PartialLinkageLogLevel { DEFAULT, SILENT }
}

data class PartialLinkageConfig(val logLevel: ImportedLogLevels.PartialLinkageLogLevel)

fun configurePartialLinkage() {
    PartialLinkageConfig(SILENT)
}
