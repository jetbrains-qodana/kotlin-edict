fun recordNonDefaultTextValue(value: Any, events: MutableList<String>) {
    if (value is String) events.add("non-default text value")
    if (value !is CharSequence) events.add("non-default text value")
}
