fun recordNumericKinds(value: Any, events: MutableList<String>) {
    if (value is Number) events.add("numeric")
    if (value is Int) events.add("numeric")
}
