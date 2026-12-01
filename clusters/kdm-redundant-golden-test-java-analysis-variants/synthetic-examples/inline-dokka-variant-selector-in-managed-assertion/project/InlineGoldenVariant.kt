package org.jetbrains.kotlin.analysis.test.data.manager

import java.nio.file.Path

fun assertDeclarationIds(testDataPath: Path, actual: String) {
    ManagedTestAssertions.assertEqualsToTestDataFile(
        testDataPath = testDataPath,
        actual = actual,
        variantChain = if (java.lang.Boolean.getBoolean("org.jetbrains.dokka.analysis.enableExperimentalSymbolsJavaAnalysis")) {
            listOf("java-symbols")
        } else {
            emptyList()
        },
        extension = ".txt",
    )
}

object ManagedTestAssertions {
    fun assertEqualsToTestDataFile(testDataPath: Path, actual: String?, variantChain: List<String>, extension: String) {}
}
