package org.jetbrains.kotlin.konan.test.klib

import org.jetbrains.kotlin.cli.common.ExitCode
import org.jetbrains.kotlin.konan.test.blackbox.support.LoggedData
import org.jetbrains.kotlin.konan.test.blackbox.support.settings.KotlinNativeHome
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.time.Duration

private fun logCompilerCall(
    exitCode: ExitCode,
    output: ByteArrayOutputStream,
    nativeHome: File,
    compilerArgs: List<String>,
    environment: LoggedData.JVMEnvironment,
    duration: Duration,
): LoggedData.CompilationToolCall {
    val compilerOutput = output.toString(Charsets.UTF_8.name())
    return LoggedData.CompilationToolCall(
        toolName = "COMPILER",
        input = null,
        parameters = LoggedData.CompilerParameters(KotlinNativeHome(nativeHome), compilerArgs.toTypedArray(), environment),
        exitCode = exitCode,
        toolOutput = compilerOutput,
        toolOutputHasErrors = exitCode != ExitCode.OK, // An approximation: the output is not parsed.
        duration = duration,
    )
}
