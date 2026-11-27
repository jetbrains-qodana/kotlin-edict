package org.jetbrains.kotlin.test.klib

import org.jetbrains.kotlin.cli.common.ExitCode

data class CustomKlibCompilerException(
    val exitCode: ExitCode,
    val compilerOutput: String,
    val compilerCallLog: String? = null,
) : Exception("Compilation failed with exit code $exitCode\n${compilerCallLog ?: compilerOutput}") {
    /**
     * Returns the same text as [Throwable.toString], not the one that a data class generates. A stack trace starts with this text,
     * and with [compilerCallLog] set, the generated one would print the compiler output twice: as [compilerOutput], and as a part
     * of [compilerCallLog].
     *
     * The text is spelled out, because a call of `super.toString()` is reported as deprecated here.
     */
    override fun toString(): String = "${javaClass.name}: $message"
}
