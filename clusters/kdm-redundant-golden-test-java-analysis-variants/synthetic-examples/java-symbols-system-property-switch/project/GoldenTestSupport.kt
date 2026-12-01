package org.jetbrains.kotlin.documentation.analyzer

internal val dokkaJavaSymbolsVariantChain: List<String>
    get() = if (java.lang.Boolean.getBoolean("org.jetbrains.dokka.analysis.enableExperimentalSymbolsJavaAnalysis")) {
        listOf("java-symbols")
    } else {
        emptyList()
    }
