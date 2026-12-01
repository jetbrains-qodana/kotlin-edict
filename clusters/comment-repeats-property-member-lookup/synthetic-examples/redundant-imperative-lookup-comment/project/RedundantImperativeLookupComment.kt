package edict.examples.propertycomment

internal class Config(val timeout: Int)

internal class Client(config: Config) {
    // Use the timeout from the config.
    val timeout = config.timeout
}
