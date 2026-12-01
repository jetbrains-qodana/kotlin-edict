package org.jetbrains.kotlin.gradle.targets.js.testing

import java.io.File

internal class KotlinWasmNode(
    kotlinJsTest: KotlinJsTest,
) : KotlinJsTestFramework {
    @Transient
    override val compilation: KotlinJsIrCompilation = kotlinJsTest.compilation

    private val startUnitTestsExport: String = when (compilation.target.wasmTargetType) {
        KotlinWasmTargetType.WASI -> WASM_WASI_START_UNIT_TESTS_EXPORT
        KotlinWasmTargetType.JS -> WASM_JS_START_UNIT_TESTS_EXPORT
        null -> throw IllegalStateException("Wasm target type is not set")
    }

    override fun createTestExecutionSpec(
        task: KotlinJsTest,
        launchOpts: ProcessLaunchOptions,
        nodeJsArgs: MutableList<String>,
        debug: Boolean,
    ): TCServiceMessagesTestExecutionSpec {
        val testRunnerFile = writeWasmUnitTestRunner(
            workingDir = launchOpts.workingDir.getFile(),
            compiledFile = task.inputFileProperty.get().asFile,
            startUnitTestsExport = startUnitTestsExport,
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
internal const val WASM_WASI_START_UNIT_TESTS_EXPORT = "startunittests"

internal fun writeWasmUnitTestRunner(workingDir: File, compiledFile: File, startUnitTestsExport: String): File = TODO()

enum class KotlinWasmTargetType { WASI, JS }

abstract class KotlinJsIrTarget : KotlinWasmTargetDsl {
    override var wasmTargetType: KotlinWasmTargetType? = null
        internal set
}

interface KotlinWasmTargetDsl {
    val wasmTargetType: KotlinWasmTargetType?
}

open class KotlinJsCompilation internal constructor(open val target: KotlinJsIrTarget)
open class KotlinJsIrCompilation internal constructor(target: KotlinJsIrTarget) : KotlinJsCompilation(target)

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
