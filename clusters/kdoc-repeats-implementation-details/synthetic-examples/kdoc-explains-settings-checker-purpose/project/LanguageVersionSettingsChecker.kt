class CheckerContext
class DiagnosticReporter

abstract class LanguageVersionSettingsChecker {
    /**
     * This API allows us to check language version settings independently of particular code pieces.
     */
    abstract fun check(context: CheckerContext, reporter: DiagnosticReporter)
}
