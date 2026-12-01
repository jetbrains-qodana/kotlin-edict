package edict.examples.propertycomment

internal class RoutingConfig(val primaryEndpoint: String, val fallbackForPrimaryEndpoint: String)

internal class Router(config: RoutingConfig) {
    // Reads the primary endpoint from the config.
    val backupEndpoint = config.fallbackForPrimaryEndpoint
}
