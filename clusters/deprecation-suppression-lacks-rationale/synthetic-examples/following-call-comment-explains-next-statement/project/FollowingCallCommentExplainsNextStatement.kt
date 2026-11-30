@Deprecated("Use the new registration API")
private fun registerLegacyHandler() = Unit

private fun warmCache() = Unit

fun startHandler() {
    @Suppress("DEPRECATION")
    registerLegacyHandler()
    // Warm the cache via this call to avoid a slow first request.
    warmCache()
}
