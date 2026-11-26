package review.allowed

enum class PartialLinkageLogLevel {
    DEFAULT,
    SILENT,
}

fun selectLogLevel(level: PartialLinkageLogLevel): PartialLinkageLogLevel = level

fun configureLogging() {
    selectLogLevel(PartialLinkageLogLevel.SILENT)
}
