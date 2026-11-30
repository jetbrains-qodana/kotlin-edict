private interface IncrementalCompilationComponents

/*
 * This interface is used by custom IC components implementation in IntelliJ.
 */
@Deprecated("Mark the previous build's output as precompiled instead")
private interface IncrementalCompilationComponentsWithCustomScope : IncrementalCompilationComponents {
    fun createSearchScope(): List<String>
}

/** Converts previous build output provided via the custom scope to classpath roots. */
private fun IncrementalCompilationComponents.precompiledOutputRootsFromCustomScope(): List<String>? {

    @Suppress("DEPRECATION")
    if (this !is IncrementalCompilationComponentsWithCustomScope) return null
    return createSearchScope()
}
