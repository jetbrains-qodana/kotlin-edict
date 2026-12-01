package org.jetbrains.kotlin.gradle.targets.js.testing

import java.io.File

internal class KotlinWasmNode(targetType: KotlinWasmTargetType) : KotlinJsTestFramework {
    private val startUnitTestsExport = if (targetType == KotlinWasmTargetType.WASI) {
        "startunittests"
    } else {
        "startUnitTests"
    }

    override fun createTestExecutionSpec(workingDir: File): File =
        writeWasmUnitTestRunner(workingDir, startUnitTestsExport)
}

internal enum class KotlinWasmTargetType { WASI, JS }

internal interface KotlinJsTestFramework {
    fun createTestExecutionSpec(workingDir: File): File
}

private fun writeWasmUnitTestRunner(workingDir: File, startUnitTestsExport: String): File = TODO()
