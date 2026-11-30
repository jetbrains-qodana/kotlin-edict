import java.nio.file.Path
import kotlin.io.path.nameWithoutExtension

object ManagedTestAssertions {
    fun assertEqualsToTestDataFile(
        testDataPath: Path,
        actual: String?,
        variantChain: TestVariantChain,
        extension: String,
        mode: TestDataManagerMode = TestDataManagerMode.currentMode,
        sanitizer: (String) -> String = { it },
    ): Unit = context(TestDataContext.build(testDataPath, variantChain, extension, mode, sanitizer)) {
        assertEqualsToTestDataFile(actual)
    }

    context(context: TestDataContext)
    private fun assertEqualsToTestDataFile(actual: String?) {
        error("Test data comparison omitted")
    }
}

typealias TestVariantChain = List<String>

enum class TestDataManagerMode {
    CHECK,
    UPDATE;

    companion object {
        val currentMode: TestDataManagerMode
            get() = when (System.getProperty("org.jetbrains.kotlin.testDataManager.options.mode")?.lowercase()) {
                "update" -> UPDATE
                else -> CHECK
            }
    }
}

internal class TestDataContext private constructor(
    val testDataPath: Path,
    val readableFiles: List<Path>,
    val variantChain: TestVariantChain,
    val mode: TestDataManagerMode,
    val sanitizer: (String) -> String,
) {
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
