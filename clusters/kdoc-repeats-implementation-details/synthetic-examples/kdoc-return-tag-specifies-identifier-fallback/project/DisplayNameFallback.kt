class AccountDirectory(private val displayNames: Map<String, String>) {
    /**
     * @return The display name or the account identifier.
     */
    fun findDisplayName(accountIdentifier: String): String =
        displayNames[accountIdentifier] ?: accountIdentifier
}
