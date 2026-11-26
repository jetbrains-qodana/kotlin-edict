import java.io.File
import java.io.IOException

sealed class ArgumentParseDiagnostic {
    class ArgfileError(val message: String) : ArgumentParseDiagnostic()
}

private fun readFailure(file: File, error: IOException): ArgumentParseDiagnostic =
    ArgumentParseDiagnostic.ArgfileError("Cannot read argfile '${file.absolutePath}': $error")
