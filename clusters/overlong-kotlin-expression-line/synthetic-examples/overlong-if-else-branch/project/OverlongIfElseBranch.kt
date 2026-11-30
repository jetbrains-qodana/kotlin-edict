fun selectSnapshot(preferCachedSnapshot: Boolean): String {
    val mostRecentSnapshotFromTheLocalIncrementalCompilationCache = "cache"
    val snapshotReconstructedFromTheLastSuccessfulCompilation = "rebuilt"
    return if (preferCachedSnapshot) mostRecentSnapshotFromTheLocalIncrementalCompilationCache else snapshotReconstructedFromTheLastSuccessfulCompilation
}
