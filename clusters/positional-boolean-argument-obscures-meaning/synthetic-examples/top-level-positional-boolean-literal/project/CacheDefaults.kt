package review.booleanarguments

private class CacheOptions(val enabled: Boolean)

private fun configureCache(cacheEnabled: Boolean): CacheOptions = CacheOptions(enabled = cacheEnabled)

private fun defaults(): CacheOptions = configureCache(true)
