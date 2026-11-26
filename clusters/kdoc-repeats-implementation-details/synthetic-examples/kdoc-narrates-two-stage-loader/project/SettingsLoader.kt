interface SettingsReader {
    fun readText(): String
    fun parseSettings(text: String): Settings
}

class Settings(val text: String)

/**
 * First stores the reader's text in contents, then puts the result of parseSettings in settings and returns settings.
 */
fun loadSettings(reader: SettingsReader): Settings {
    val contents = reader.readText()
    val settings = reader.parseSettings(contents)
    return settings
}
