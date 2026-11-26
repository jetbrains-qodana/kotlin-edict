class CandidateMatcher(private val candidates: List<String>) {
    fun lastCandidateMatches(query: String): Boolean {
        var matched = false
        for (candidate in candidates) {
            if (candidate == query) {
                matched = true
            } else {
                matched = false
            }
        }
        return matched
    }
}
