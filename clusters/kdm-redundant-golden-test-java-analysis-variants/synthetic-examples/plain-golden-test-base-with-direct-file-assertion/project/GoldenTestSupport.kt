package org.jetbrains.kotlin.documentation.analyzer

import java.io.File
import java.nio.file.Path

abstract class AbstractKdmGoldenTest {
    protected fun assertMatchesGoldenTextFile(actual: String, testDataFile: File, extension: String) {
        val expectedFile = File(testDataFile.parentFile, testDataFile.nameWithoutExtension + "." + extension.removePrefix("."))
        JUnit5Assertions.assertEqualsToFile(expectedFile, actual)
    }
}

abstract class Assertions {
    fun assertEqualsToFile(expectedFile: File, actual: String, sanitizer: (String) -> String = { it }) {
        assertEqualsToFile(expectedFile, actual, sanitizer) { "Actual data differs from file content" }
    }

    fun assertEqualsToFile(expectedFile: Path, actual: String, sanitizer: (String) -> String = { it }) {
        assertEqualsToFile(expectedFile.toFile(), actual, sanitizer)
    }

    abstract fun assertEqualsToFile(
        expectedFile: File,
        actual: String,
        sanitizer: (String) -> String = { it },
        message: () -> String,
    )
}

abstract class AssertionsService : Assertions()

object JUnit5Assertions : AssertionsService() {
    override fun assertEqualsToFile(expectedFile: File, actual: String, sanitizer: (String) -> String, message: () -> String) {}
}
