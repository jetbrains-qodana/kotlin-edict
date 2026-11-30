package edict.examples.testdataassertion

import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.nameWithoutExtension

object ManagedTestAssertions {
    fun assertEqualsToTestDataFile(
        testDataPath: Path,
        actual: String?,
        variantChain: TestVariantChain,
        extension: String,
        mode: TestDataManagerMode = TestDataManagerMode.currentMode,
        sanitizer: (String) -> String = { it },
    ): Unit =
        assertEqualsToTestDataFile(actual, context = TestDataContext.build(testDataPath, variantChain, extension, mode, sanitizer))

    context(context: TestDataContext)
    private fun assertEqualsToTestDataFile(actual: String?) {
        if (actual == null) {
            handleFileShouldNotExist()
            return
        }
        val normalizedActual = normalizeContent(actual)
        val expectedFile = context.readTargetFile
        if (expectedFile == null) {
            handleMissingFile(normalizedActual)
            return
        }
        TODO()
    }

    context(context: TestDataContext)
    private fun handleFileShouldNotExist(): Unit = TODO()

    context(context: TestDataContext)
    private fun normalizeContent(content: String): String = TODO()

    context(context: TestDataContext)
    private fun handleMissingFile(actual: String): Unit = TODO()
}

typealias TestVariantChain = List<String>

enum class TestDataManagerMode {
    CHECK,
    UPDATE;

    companion object {
        val currentMode: TestDataManagerMode
            get() = TODO()
    }
}

internal class TestDataContext private constructor(
    val testDataPath: Path,
    val readableFiles: List<Path>,
    val variantChain: TestVariantChain,
    val mode: TestDataManagerMode,
    val sanitizer: (String) -> String,
) {
    val readTargetFile: Path?
        get() = readableFiles.firstOrNull { it.exists() }

    companion object {
        fun build(
            testDataPath: Path,
            variantChain: TestVariantChain,
            extension: String,
            mode: TestDataManagerMode,
            sanitizer: (String) -> String,
        ): TestDataContext {
            val baseName = testDataPath.nameWithoutExtension
            val directory = testDataPath.parent
            val ext = "." + extension.removePrefix(".")
            val readableFiles = buildList {
                for (variant in variantChain.asReversed()) {
                    add(directory.resolve("$baseName.$variant$ext"))
                }
                add(directory.resolve("$baseName$ext"))
            }
            return TestDataContext(testDataPath, readableFiles, variantChain, mode, sanitizer)
        }
    }
}
