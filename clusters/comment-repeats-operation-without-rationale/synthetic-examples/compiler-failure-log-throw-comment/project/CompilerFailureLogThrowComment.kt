import java.io.File
import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.konan.test.blackbox.support.LoggedData
import org.jetbrains.kotlin.test.model.BinaryArtifacts

private class NativeExecutableWithCompilerCall(
    executable: File,
    val loggedCompilerCall: LoggedData.CompilerCall,
) : BinaryArtifacts.Native(executable)

private data class CustomKlibCompilerException(
    val exitCode: ExitCode,
    val compilerOutput: String,
    val compilerCallLog: String? = null,
) : Exception("Compilation failed with exit code $exitCode\n${compilerCallLog ?: compilerOutput}")

private fun compilationResult(
    exitCode: ExitCode,
    executableFile: File,
    compilerOutput: String,
    loggedCompilerCall: LoggedData.CompilationToolCall,
): BinaryArtifacts.Native {
    if (exitCode == ExitCode.OK) {
        return NativeExecutableWithCompilerCall(executableFile, loggedCompilerCall)
    } else {
        // Throw an exception to abort further test execution. Its message includes the log of the compiler call.
        throw CustomKlibCompilerException(exitCode, compilerOutput, loggedCompilerCall.toString())
    }
}
