package org.jetbrains.kotlin.gradle.targets.js

import java.io.File

internal class WasmTestRunnerOptions(var startUnitTestsExport: String = "startUnitTests")

internal fun writeWasmUnitTestRunner(outputFile: File, options: WasmTestRunnerOptions) {
    outputFile.writeText(
        """
        import * as exports from './compiled.mjs';
        exports["${options.startUnitTestsExport}"]?.();
        """.trimIndent()
    )
}
