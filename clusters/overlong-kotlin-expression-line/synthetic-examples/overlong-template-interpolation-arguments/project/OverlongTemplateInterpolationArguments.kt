fun reportConflict(previous: String, current: String): String {
    fun describeConflict(previous: String, current: String): String = "$previous -> $current"

    val previousSnapshotFromTheIncrementalCompilationCache = previous
    val currentSnapshotFromTheIncrementalCompilationRunner = current
    return "Cached compilation state disagrees with the current input: ${describeConflict(previousSnapshotFromTheIncrementalCompilationCache, currentSnapshotFromTheIncrementalCompilationRunner)}"
}
