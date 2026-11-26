/** With [failOnMissing], `true` throws [IllegalArgumentException] listing all missing keys, `false` returns non-missing keys with duplicates preserved. */
fun resolveKeys(keys: List<String>, knownKeys: Set<String>, failOnMissing: Boolean): List<String> {
    val missingKeys = keys.filterNot(knownKeys::contains)
    require(!failOnMissing || missingKeys.isEmpty()) { "Unknown keys: $missingKeys" }
    return keys.filter(knownKeys::contains)
}
