package org.jetbrains.kotlin.konan.test.blackbox

import java.io.ByteArrayOutputStream
import java.io.File
import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.konan.test.blackbox.support.LoggedData
import org.jetbrains.kotlin.konan.test.blackbox.support.settings.KotlinNativeHome
import kotlin.time.Duration

private fun logCompilerCall(
    nativeHome: File,
    compilerArgs: List<String>,
    environment: LoggedData.JVMEnvironment,
    exitCode: ExitCode,
    output: ByteArrayOutputStream,
    duration: Duration,
): LoggedData.CompilerCall {
    val compilerOutput = output.toString(Charsets.UTF_8.name())
    val loggedCompilerCall = LoggedData.CompilationToolCall(
        toolName = "COMPILER",
        input = null,
        parameters = LoggedData.CompilerParameters(KotlinNativeHome(nativeHome), compilerArgs.toTypedArray(), environment),
        exitCode = exitCode,
        toolOutput = compilerOutput,
        toolOutputHasErrors = exitCode != ExitCode.OK, // An approximation: the output is not parsed.
        duration = duration,
    )
    return loggedCompilerCall
}
