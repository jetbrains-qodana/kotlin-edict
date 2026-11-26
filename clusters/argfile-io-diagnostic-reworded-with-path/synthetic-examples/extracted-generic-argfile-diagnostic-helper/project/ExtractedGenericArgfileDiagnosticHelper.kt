import java.io.File
import java.io.IOException

sealed class ArgumentParseDiagnostic {
    class ArgfileError(val message: String) : ArgumentParseDiagnostic()
}

private fun File.readFailure(error: IOException): ArgumentParseDiagnostic =
    ArgumentParseDiagnostic.ArgfileError("Cannot read argfile '$absolutePath': $error")