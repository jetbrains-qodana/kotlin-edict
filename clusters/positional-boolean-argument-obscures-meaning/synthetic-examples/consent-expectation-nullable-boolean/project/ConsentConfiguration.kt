package review.booleanarguments

private data class ConsentConfiguration(
    val globalConsent: Boolean?,
    val localConsent: Boolean?,
    val expected: Boolean?,
)

private fun refusedConsentCase(globalConsent: Boolean?, localConsent: Boolean?): ConsentConfiguration =
    ConsentConfiguration(globalConsent, localConsent, false)
