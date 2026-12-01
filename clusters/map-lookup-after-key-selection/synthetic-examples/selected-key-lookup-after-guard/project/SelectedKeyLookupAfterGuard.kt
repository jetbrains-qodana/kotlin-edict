fun findEnabledLabel(labels: Map<String, String>, prefix: String): String? {
    val key = labels.keys.firstOrNull { it.startsWith(prefix) } ?: return null
    if (key.endsWith(".disabled")) return null
    return labels[key]
}
