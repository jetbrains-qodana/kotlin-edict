package org.jetbrains.kotlin.gradle.targets.js

import java.io.File

internal fun writeWasmUnitTestRunner(outputFile: File, compiledModulePath: String, startUnitTestsExport: String) {
    outputFile.writeText(
        """
        const exports = await import("./$compiledModulePath");
        exports["$startUnitTestsExport"]?.();
        """.trimIndent()
    )
}
