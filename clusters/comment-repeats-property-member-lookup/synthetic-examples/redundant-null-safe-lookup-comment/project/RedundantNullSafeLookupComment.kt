package edict.examples.propertycomment

internal class Config(val timeout: Int)

internal class Client(private val config: Config?) {
    // Reads the timeout from the config.
    val timeout: Int?
        get() = config?.timeout
}
