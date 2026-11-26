class CompilationResult
class TestBuildMetricsCollector
class Module {
    fun compileIncrementally(collector: TestBuildMetricsCollector): CompilationResult = CompilationResult()
}

/**
 * Invokes [Module.compileIncrementally] with autoconfiguration of the metrics collector.
 * The passed metrics collector will be accessible in [assertions] as [TestBuildMetricsCollector].
 */
fun Module.compileIncrementallyWithMetrics(
    assertions: CompilationResult.(TestBuildMetricsCollector) -> Unit = {},
): CompilationResult {
    val collector = TestBuildMetricsCollector()
    return compileIncrementally(collector).also { result -> result.assertions(collector) }
}
