package org.jetbrains.kotlin.showcase.feedback.booleanAccumulationLoopCanUseAny

class CandidateMatcher(private val candidates: List<String>) {
    fun contains(query: String): Boolean {
        var matched = false
        for (candidate in candidates) {
            if (!matched && candidate == query) matched = true
        }
        return matched
    }
}