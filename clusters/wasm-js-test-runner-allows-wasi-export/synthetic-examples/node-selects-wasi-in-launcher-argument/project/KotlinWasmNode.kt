package org.jetbrains.kotlin.gradle.targets.js.testing

import java.io.File

internal class KotlinWasmNode(private val targetType: KotlinWasmTargetType) : KotlinJsTestFramework {
    override fun createTestExecutionSpec(workingDir: File): File = writeWasmUnitTestRunner(
        workingDir,
        startUnitTestsExport = when (targetType) {
            KotlinWasmTargetType.WASI -> "startunittests"
            KotlinWasmTargetType.JS -> "startUnitTests"
        },
    )
}

internal enum class KotlinWasmTargetType { WASI, JS }

internal interface KotlinJsTestFramework {
    fun createTestExecutionSpec(workingDir: File): File
}

private fun writeWasmUnitTestRunner(workingDir: File, startUnitTestsExport: String): File = TODO()
