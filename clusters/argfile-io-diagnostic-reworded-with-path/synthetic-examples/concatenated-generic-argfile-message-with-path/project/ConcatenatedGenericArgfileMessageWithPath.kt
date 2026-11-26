import java.io.File
import java.io.IOException

sealed class ArgumentParseDiagnostic {
    class ArgfileError(val message: String) : ArgumentParseDiagnostic()
}

private fun File.expand(diagnostics: MutableList<ArgumentParseDiagnostic>): List<String> {
    return try {
        emptyList()
    } catch (e: IOException) {
        diagnostics += ArgumentParseDiagnostic.ArgfileError("Cannot read argfile: " + absolutePath + ": " + e)
        emptyList()
    }
}