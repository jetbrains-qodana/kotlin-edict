interface Configuration {
    /** Whether the inherited option [name] is enabled. */
    fun isOptionEnabled(name: String): Boolean
}
