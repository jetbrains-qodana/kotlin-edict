package edict.examples.indexedpreviewlookup

@RequiresOptIn
annotation class PreviewSettingsLookup

class Settings(private val values: Map<String, String>) {
    @PreviewSettingsLookup
    operator fun get(key: String): String? = values[key]
}

@OptIn(PreviewSettingsLookup::class)
fun printSetting(settings: Settings, key: String) {
    require(key.isNotBlank())
    println(settings[key])
}
