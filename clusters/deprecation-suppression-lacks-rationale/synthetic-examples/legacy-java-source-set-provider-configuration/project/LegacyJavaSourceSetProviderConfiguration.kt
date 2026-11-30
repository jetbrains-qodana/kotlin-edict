private class CompileTask(var enabled: Boolean = true)

private class CompileTaskProvider(private val task: CompileTask) {
    fun configure(action: (CompileTask) -> Unit) = action(task)
}

private class Compilation {
    val defaultCompileJavaProvider = CompileTaskProvider(CompileTask())
    private var legacyCompileJavaTask: CompileTask? = null

    @Deprecated("Check the default Java source set instead")
    fun maybeCreateJavaSourceSet() {
        legacyCompileJavaTask = CompileTask()
    }
}

private class Compilations(private val compilations: List<Compilation>) {
    fun all(action: (Compilation) -> Unit) = compilations.forEach(action)
}

private fun configureLegacyJavaSourceSets(compilations: Compilations) {
    compilations.all { compilation ->
        @Suppress("DEPRECATION")
        compilation.maybeCreateJavaSourceSet()

        /* Disabling new default Java source sets compilation tasks as they conflict with tasks created via this method */
        compilation.defaultCompileJavaProvider.configure { it.enabled = false }
    }
}
