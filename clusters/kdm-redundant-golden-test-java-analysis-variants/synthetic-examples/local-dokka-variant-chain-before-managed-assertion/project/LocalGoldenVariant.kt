package org.jetbrains.kotlin.analysis.test.data.manager

import java.nio.file.Path

fun assertDocumentationModel(testDataPath: Path, actual: String) {
    val variantChain = if (java.lang.Boolean.getBoolean("org.jetbrains.dokka.analysis.enableExperimentalSymbolsJavaAnalysis")) {
        listOf("java-symbols")
    } else {
        emptyList()
    }
    ManagedTestAssertions.assertEqualsToTestDataFile(testDataPath, actual, variantChain, ".kdm.json")
}

object ManagedTestAssertions {
    fun assertEqualsToTestDataFile(testDataPath: Path, actual: String?, variantChain: List<String>, extension: String) {}
}
