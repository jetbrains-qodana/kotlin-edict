package org.jetbrains.kotlin.gradle.targets.js

import java.io.File

internal data class WasmTestRunnerOptions(val startUnitTestsExport: String)

internal fun writeWasmUnitTestRunner(outputFile: File, compiledModulePath: String, options: WasmTestRunnerOptions) {
    outputFile.writeText(
        """
        import * as exports from './$compiledModulePath';
        exports["${options.startUnitTestsExport}"]?.();
        """.trimIndent()
    )
}
