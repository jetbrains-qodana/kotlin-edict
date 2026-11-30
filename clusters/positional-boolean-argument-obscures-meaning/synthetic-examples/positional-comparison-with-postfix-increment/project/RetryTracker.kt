package review.booleanarguments

private data class RetryPolicy(val automaticRetry: Boolean)

private fun configureRetry(allowAutomaticRetry: Boolean): RetryPolicy =
    RetryPolicy(automaticRetry = allowAutomaticRetry)

private class RetryTracker(private val retryLimit: Int) {
    private var attemptCount = 0

    fun policyForNextAttempt(): RetryPolicy = configureRetry(attemptCount++ < retryLimit)
}
