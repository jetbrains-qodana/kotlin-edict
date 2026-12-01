package edict.examples.propertycomment

internal class Config(val timeout: Int)

internal class Client(config: Config) {
    // Reads the timeout from the config.
    // Keep this in sync with the server so requests do not outlive its lease.
    val timeout = config.timeout
}
