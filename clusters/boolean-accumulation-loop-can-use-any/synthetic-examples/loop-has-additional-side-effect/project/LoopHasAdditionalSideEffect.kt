class CandidateMatcher(private val candidates: List<String>) {
    fun containsWithAudit(query: String, visited: MutableList<String>): Boolean {
        var matched = false
        for (candidate in candidates) {
            visited.add(candidate)
            if (candidate == query) {
                matched = true
            }
        }
        return matched
    }
}
