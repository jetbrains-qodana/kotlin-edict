import java.io.File
import java.io.IOException

sealed class ArgumentParseDiagnostic {
    class ArgfileError(val message: String) : ArgumentParseDiagnostic()
}

private fun File.expand(diagnostics: MutableList<ArgumentParseDiagnostic>): List<String> {
    return try {
        bufferedReader(Charsets.UTF_8).use { emptyList() }
    } catch (e: IOException) {
        diagnostics += ArgumentParseDiagnostic.ArgfileError("Error while reading argfile: $e")
        emptyList()
    }
}
