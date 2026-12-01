package org.jetbrains.kotlin.gradle.targets.js

import java.io.File

internal const val WASM_JS_START_UNIT_TESTS_EXPORT = "startUnitTests"

internal fun writeWasmJsUnitTestRunner(workingDir: File, compiledFile: File): File {
    val static = workingDir.resolve("static").also {
        it.mkdirs()
    }

    val testRunnerFile = static.resolve("runUnitTests.mjs")
    testRunnerFile.writeText(
        """
        import * as exports from './${compiledFile.relativeTo(static).invariantSeparatorsPath}';
        exports["$WASM_JS_START_UNIT_TESTS_EXPORT"]?.();
        """.trimIndent()
    )
    return testRunnerFile
}
