package org.jetbrains.kotlin.konan.test.klib

import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.konan.test.blackbox.support.LoggedData
import org.jetbrains.kotlin.test.klib.CustomKlibCompilerException
import org.jetbrains.kotlin.test.model.BinaryArtifacts
import java.io.File

class NativeExecutableWithCompilerCall(
    executable: File,
    val loggedCompilerCall: LoggedData.CompilerCall,
) : BinaryArtifacts.Native(executable)

private fun finishCompilation(
    executableFile: File,
    exitCode: ExitCode,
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
