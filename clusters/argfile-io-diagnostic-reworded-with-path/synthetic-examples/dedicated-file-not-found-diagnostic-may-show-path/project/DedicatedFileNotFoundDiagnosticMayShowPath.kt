import java.io.File
import java.io.FileNotFoundException

sealed class ArgumentParseDiagnostic {
    class ArgfileError(val message: String) : ArgumentParseDiagnostic()
}

private fun File.expand(diagnostics: MutableList<ArgumentParseDiagnostic>): List<String> {
    return try {
        emptyList()
    } catch (_: FileNotFoundException) {
        diagnostics += ArgumentParseDiagnostic.ArgfileError("Argfile not found: '$absolutePath'.")
        emptyList()
    }
}