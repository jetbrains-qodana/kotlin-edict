/**
 * @param strict For remote requests only: `true` uses strict validation, `false` uses non-strict validation.
 */
fun acceptsRequest(payload: String, remote: Boolean, strict: Boolean): Boolean =
    if (remote && strict) payload.all { it.isLetterOrDigit() } else payload.isNotBlank()
