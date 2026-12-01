package org.jetbrains.kotlin.gradle.targets.js.testing

import java.io.File

internal class KotlinWasmNode(
    kotlinJsTest: KotlinJsTest,
) : KotlinJsTestFramework {
    @Transient
    override val compilation: KotlinJsIrCompilation = kotlinJsTest.compilation

    override fun createTestExecutionSpec(
        task: KotlinJsTest,
        launchOpts: ProcessLaunchOptions,
        nodeJsArgs: MutableList<String>,
        debug: Boolean,
    ): TCServiceMessagesTestExecutionSpec {
        val testRunnerFile = writeWasmJsUnitTestRunner(
            workingDir = launchOpts.workingDir.getFile(),
            compiledFile = task.inputFileProperty.get().asFile,
        )

        val args = mutableListOf<String>()
        with(args) {
            addAll(nodeJsArgs)
            add(testRunnerFile.absolutePath)
        }
        return TCServiceMessagesTestExecutionSpec(
            processLaunchOptions = launchOpts,
            processArgs = args,
            checkExitCode = false,
            dryRunArgs = args + "--dryRun",
        )
    }
}

internal const val WASM_JS_START_UNIT_TESTS_EXPORT = "startUnitTests"

internal fun writeWasmJsUnitTestRunner(workingDir: File, compiledFile: File): File {
    val static = workingDir.resolve("static").also { it.mkdirs() }
    val testRunnerFile = static.resolve("runUnitTests.mjs")
    testRunnerFile.writeText(
        """
        import * as exports from './${compiledFile.relativeTo(static).invariantSeparatorsPath}';
        exports["$WASM_JS_START_UNIT_TESTS_EXPORT"]?.();
        """.trimIndent()
    )
    return testRunnerFile
}

open class KotlinJsIrCompilation internal constructor()

abstract class KotlinJsTest {
    abstract var compilation: KotlinJsIrCompilation
    abstract val inputFileProperty: RegularFileProperty
}

interface RequiresNpmDependencies {
    val compilation: KotlinJsIrCompilation
}

interface KotlinJsTestFramework : RequiresNpmDependencies {
    fun createTestExecutionSpec(
        task: KotlinJsTest,
        launchOpts: ProcessLaunchOptions,
        nodeJsArgs: MutableList<String>,
        debug: Boolean,
    ): TestExecutionSpec
}

interface ProcessLaunchOptions {
    val workingDir: Provider<Directory>
}

interface Provider<T> {
    fun get(): T
}

interface Directory {
    val asFile: File
}

interface RegularFile {
    val asFile: File
}

interface RegularFileProperty : Provider<RegularFile>

internal fun Provider<Directory>.getFile(): File = get().asFile

interface TestExecutionSpec

open class TCServiceMessagesTestExecutionSpec(
    internal val processLaunchOptions: ProcessLaunchOptions,
    val processArgs: List<String>,
    val checkExitCode: Boolean,
    val dryRunArgs: List<String>? = null,
) : TestExecutionSpec
