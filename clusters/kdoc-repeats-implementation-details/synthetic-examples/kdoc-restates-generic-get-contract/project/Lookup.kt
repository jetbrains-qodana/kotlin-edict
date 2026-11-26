class Lookup(private val values: Map<String, String>) {
    /** Returns the [String] for [key]. */
    fun get(key: String): String = values.getValue(key)
}
