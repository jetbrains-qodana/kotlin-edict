internal val defaultTimeoutMillis = 1_000

class RequestOptions(timeoutMillis: Int) {
    private val defaultTimeoutMillis = timeoutMillis

    fun effectiveTimeoutMillis(): Int = defaultTimeoutMillis
}
