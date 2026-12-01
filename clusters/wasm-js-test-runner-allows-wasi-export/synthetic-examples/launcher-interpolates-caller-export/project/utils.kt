package org.jetbrains.kotlin.gradle.targets.js

import java.io.File

internal fun writeWasmUnitTestRunner(workingDir: File, compiledFile: File, startUnitTestsExport: String): File {
    val static = workingDir.resolve("static").also {
        it.mkdirs()
    }

    val testRunnerFile = static.resolve("runUnitTests.mjs")
    testRunnerFile.writeText(
        """
        import * as exports from './${compiledFile.relativeTo(static).invariantSeparatorsPath}';
        exports["$startUnitTestsExport"]?.();
        """.trimIndent()
    )
    return testRunnerFile
}
