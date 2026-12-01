fun firstMatchingLabel(labels: Map<String, String>, prefix: String): String? =
    labels[labels.keys.first { it.startsWith(prefix) }]
