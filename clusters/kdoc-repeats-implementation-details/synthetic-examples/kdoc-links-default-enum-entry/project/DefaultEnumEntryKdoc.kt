enum class KaSubtypingErrorTypePolicy {
    /**
     * Error types are not considered equal to or subtypes of any other type.
     *
     * [STRICT] is the default policy for the following reasons:
     *
     * 1. Treating an error type as equal to all other types allows relationships such as `Int = UnresolvedClass`.
     * 2. It forces the user to handle error types explicitly, which reduces the risk of false positives.
     */
    STRICT,
    LENIENT,
}
