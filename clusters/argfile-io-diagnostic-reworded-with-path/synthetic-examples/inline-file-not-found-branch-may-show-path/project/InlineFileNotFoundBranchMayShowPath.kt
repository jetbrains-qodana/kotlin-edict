import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

sealed class ArgumentParseDiagnostic {
    class ArgfileError(val message: String) : ArgumentParseDiagnostic()
}

private fun File.expand(diagnostics: MutableList<ArgumentParseDiagnostic>): List<String> {
    return try {
        emptyList()
    } catch (e: IOException) {
        diagnostics += ArgumentParseDiagnostic.ArgfileError(
            if (e is FileNotFoundException) "Argfile not found: '$absolutePath'." else "Error while reading argfile: $e"
        )
        emptyList()
    }
}
