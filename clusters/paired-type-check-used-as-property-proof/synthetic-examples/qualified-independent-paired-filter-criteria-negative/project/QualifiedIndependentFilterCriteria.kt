private data class Payload(val content: Any)

private fun entryIsAccepted(entry: Pair<String, Payload>): Boolean =
    listOf(entry).any { (key, value) ->
        !key.isBlank() || value.content is String
    }
