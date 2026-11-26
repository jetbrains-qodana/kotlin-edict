import java.io.File
import java.nio.file.AccessDeniedException

sealed class ArgumentParseDiagnostic {
    class ArgfileError(val message: String) : ArgumentParseDiagnostic()
}

private fun File.expand(diagnostics: MutableList<ArgumentParseDiagnostic>): List<String> {
    return try {
        emptyList()
    } catch (e: AccessDeniedException) {
        diagnostics += ArgumentParseDiagnostic.ArgfileError("Cannot read argfile '$absolutePath': $e")
        emptyList()
    }
}