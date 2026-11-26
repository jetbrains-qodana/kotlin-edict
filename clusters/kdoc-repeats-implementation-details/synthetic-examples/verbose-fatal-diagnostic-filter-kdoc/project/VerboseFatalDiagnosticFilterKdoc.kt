data class ArgumentParseDiagnostic(val isFatal: Boolean)
data class CommonToolArguments(val diagnostics: List<ArgumentParseDiagnostic>)

abstract class CliDiagnosticReporterWrapper<T> {
    /**
     * The [fatal] flag selects which diagnostics to report: `true` reports only the fatal ones, `false` only the non-fatal ones.
     *
     * The flag could be dropped entirely (reporting all diagnostics whenever a fatal error is encountered),
     * but the old behavior is preserved for backward compatibility.
     */
    fun reportDiagnostics(arguments: CommonToolArguments, fatal: Boolean): T {
        reportParseDiagnostics(arguments.diagnostics, fatal)

        if (!fatal) {
            checkAdditionalArguments(arguments)
        }

        return prepareResult()
    }

    private fun reportParseDiagnostics(diagnostics: List<ArgumentParseDiagnostic>, fatal: Boolean) {
        for (diagnostic in diagnostics) {
            if (fatal xor diagnostic.isFatal) {
                continue
            }
            report(diagnostic)
        }
    }

    private fun checkAdditionalArguments(arguments: CommonToolArguments) = Unit
    protected abstract fun report(diagnostic: ArgumentParseDiagnostic)
    protected abstract fun prepareResult(): T
}
