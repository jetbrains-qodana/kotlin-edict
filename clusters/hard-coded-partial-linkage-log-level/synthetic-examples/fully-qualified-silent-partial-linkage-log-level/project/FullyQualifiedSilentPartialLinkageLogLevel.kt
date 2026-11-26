object review {
    object qualified {
        enum class PartialLinkageLogLevel { DEFAULT, SILENT }
    }
}

data class PartialLinkageConfig(val logLevel: review.qualified.PartialLinkageLogLevel)

fun configurePartialLinkage() {
    PartialLinkageConfig(review.qualified.PartialLinkageLogLevel.SILENT)
}
