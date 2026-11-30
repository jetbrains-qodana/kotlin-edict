/**
 * @param retryCount The count of retries.
 */
fun retry(retryCount: Int, action: () -> Unit) {
    repeat(retryCount) { action() }
}
