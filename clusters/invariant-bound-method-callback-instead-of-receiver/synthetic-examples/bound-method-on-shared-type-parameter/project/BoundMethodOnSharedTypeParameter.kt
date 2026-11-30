interface ConfigurationIndex {
    fun find(key: String): String?
}

private fun findConfiguredEntry(find: (String) -> String?): String? = find("config")

fun <Index : ConfigurationIndex> findConfiguration(primary: Index, fallback: Index): String? =
    findConfiguredEntry(primary::find) ?: findConfiguredEntry(fallback::find)
