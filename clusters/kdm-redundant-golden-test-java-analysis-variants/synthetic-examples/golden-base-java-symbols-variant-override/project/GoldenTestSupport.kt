package org.jetbrains.kotlin.documentation.analyzer

import java.io.File
import java.nio.file.Path

abstract class AbstractKdmGoldenTest : ManagedTest {
    override val variantChain: List<String>
        get() = if (java.lang.Boolean.getBoolean("org.jetbrains.dokka.analysis.enableExperimentalSymbolsJavaAnalysis")) {
            listOf("java-symbols")
        } else {
            emptyList()
        }

    protected fun assertMatchesGoldenTextFile(actual: String, testDataFile: File, extension: String) {
        assertEqualsToTestDataFile(testDataFile.toPath(), actual, extension)
    }
}

typealias TestVariantChain = List<String>

interface ManagedTest {
    val variantChain: TestVariantChain get() = emptyList()
}

fun ManagedTest.assertEqualsToTestDataFile(testDataPath: Path, actual: String?, extension: String) {
    ManagedTestAssertions.assertEqualsToTestDataFile(
        testDataPath = testDataPath,
        actual = actual,
        variantChain = variantChain,
        extension = extension,
    )
}

object ManagedTestAssertions {
    fun assertEqualsToTestDataFile(testDataPath: Path, actual: String?, variantChain: TestVariantChain, extension: String) {}
}
