fun collectTypeLabel(value: Any, labels: MutableList<String>) {
    if (value is String) labels.add(typeLabel(value))
    if (value is Int) labels.add(typeLabel(value))
}

private inline fun <reified Value> typeLabel(value: Value): String = "${Value::class.simpleName}: $value"
