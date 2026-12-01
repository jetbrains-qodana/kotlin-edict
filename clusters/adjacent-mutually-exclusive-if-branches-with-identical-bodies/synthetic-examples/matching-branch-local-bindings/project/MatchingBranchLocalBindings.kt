fun recordCacheMode(useCache: Boolean, events: MutableList<String>) {
    if (useCache) {
        val message = "Cache mode selected"
        events.add(message)
    }
    if (!useCache) {
        val message = "Cache mode selected"
        events.add(message)
    }
}
