interface MessageLogger {
    fun log(message: String)
}

private fun cleanedMessages(messages: List<String>, warn: ((String) -> Unit)?): List<String> {
    val cleaned = messages.map { it.trim() }.filter { it.isNotEmpty() }
    if (warn != null && cleaned.size < messages.size) warn("Dropped blank messages")
    return cleaned
}

fun importMessages(messages: List<String>, logger: MessageLogger): List<String> =
    cleanedMessages(messages, logger::log)

fun previewMessages(messages: List<String>): List<String> = cleanedMessages(messages, null)
