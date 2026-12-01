fun recordExplicitSetting(useCache: Boolean?, events: MutableList<String>) {
    if (useCache == true) events.add("configured")
    if (useCache == false) events.add("configured")
}
