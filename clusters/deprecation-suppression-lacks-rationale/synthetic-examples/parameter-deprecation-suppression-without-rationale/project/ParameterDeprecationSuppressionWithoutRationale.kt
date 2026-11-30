@Deprecated("Use Map<String, Any?> directly", ReplaceWith("Map<String, Any?>"))
typealias Environment = Map<String, Any?>

@Deprecated("Use ScriptCompilationConfiguration instead", level = DeprecationLevel.ERROR)
// Note: all subclasses should provide the same constructor
open class ScriptTemplateAdditionalCompilerArgumentsProvider(val arguments: Iterable<String> = emptyList()) {
    open fun getAdditionalCompilerArguments(@Suppress("UNUSED_PARAMETER", "DEPRECATION") environment: Environment?): Iterable<String> =
        arguments
}
