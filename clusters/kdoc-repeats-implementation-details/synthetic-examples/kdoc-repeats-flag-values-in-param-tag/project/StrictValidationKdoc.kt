/**
 * @param strict `true` uses strict validation, `false` uses non-strict validation.
 */
fun validateToken(token: String, strict: Boolean): Boolean =
    token.isNotEmpty() && (!strict || token.all { it.isLetterOrDigit() })
