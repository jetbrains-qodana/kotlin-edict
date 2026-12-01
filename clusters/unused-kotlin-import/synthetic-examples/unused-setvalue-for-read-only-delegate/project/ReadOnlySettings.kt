import kotlin.collections.setValue

class ReadOnlySettings(initialValues: MutableMap<String, String>) {
    val displayName: String by initialValues
}
