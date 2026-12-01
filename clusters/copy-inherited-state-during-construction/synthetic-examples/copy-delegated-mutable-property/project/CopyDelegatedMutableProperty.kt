private open class DelegatedCopySettings {
    private val settings = mutableMapOf<String, Any?>("incremental" to false)
    var incremental: Boolean by settings

    open fun copyFrom(other: DelegatedCopySettings) {
        incremental = other.incremental
    }
}
