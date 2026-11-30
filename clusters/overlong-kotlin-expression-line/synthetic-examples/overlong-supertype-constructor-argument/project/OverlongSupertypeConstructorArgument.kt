open class CompilationTask(val taskDisplayName: String)

class IncrementalCompilationTaskForDependencyClasspathChanges : CompilationTask("Recompile sources when dependency classpath snapshots are no longer compatible")
