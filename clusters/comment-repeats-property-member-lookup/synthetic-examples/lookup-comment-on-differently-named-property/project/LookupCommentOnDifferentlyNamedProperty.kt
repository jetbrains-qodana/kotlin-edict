package edict.examples.propertycomment

internal class Settings(val maxRetries: Int)

internal class RetryPolicy(settings: Settings) {
    // Reads the max retries from the settings.
    val attemptLimit = settings.maxRetries
}
