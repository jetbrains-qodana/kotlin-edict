private fun entryIsAccepted(entry: Pair<String, Any>): Boolean =
    listOf(entry).any { (key, value) ->
        !key.isBlank() || value is String
    }