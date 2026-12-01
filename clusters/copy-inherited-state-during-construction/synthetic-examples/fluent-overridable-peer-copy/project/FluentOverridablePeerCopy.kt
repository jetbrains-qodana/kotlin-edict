private open class FluentCopySettings {
    private var incremental = false

    open fun copyFrom(other: FluentCopySettings): FluentCopySettings {
        incremental = other.incremental
        return this
    }
}
