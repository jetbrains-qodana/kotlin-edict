package org.jetbrains.kotlin.analysis.api.fir.generator.rendererrs

import java.io.File
import kotlin.reflect.KClass
import kotlin.reflect.KType

object DiagnosticFactoryToPsiElementMapRenderer : DiagnosticListRenderer() {
    private val containerFqNames: Map<String, String> = linkedMapOf(
        "FirErrors" to "org.jetbrains.kotlin.fir.analysis.diagnostics.FirErrors",
        "FirJvmErrors" to "org.jetbrains.kotlin.fir.analysis.diagnostics.jvm.FirJvmErrors",
        "FirJsErrors" to "org.jetbrains.kotlin.fir.analysis.diagnostics.js.FirJsErrors",
        "FirNativeErrors" to "org.jetbrains.kotlin.fir.analysis.diagnostics.native.FirNativeErrors",
        "FirWasmErrors" to "org.jetbrains.kotlin.fir.analysis.diagnostics.wasm.FirWasmErrors",
        "FirWebCommonErrors" to "org.jetbrains.kotlin.fir.analysis.diagnostics.web.common.FirWebCommonErrors",
        "FirSyntaxErrors" to "org.jetbrains.kotlin.fir.builder.FirSyntaxErrors",
    )

    override fun render(file: File, diagnosticList: DiagnosticList, packageName: String, starImportsToAdd: Set<String>) {
        val diagnostics = diagnosticList.allDiagnostics
        val diagnosticsByContainer = diagnostics.groupBy { it.containingObjectName }
        require(diagnosticsByContainer.keys == containerFqNames.keys) {
            val unknownContainers = diagnosticsByContainer.keys - containerFqNames.keys
            val redundantContainers = containerFqNames.keys - diagnosticsByContainer.keys
            buildString {
                appendLine("Unregistered diagnostic containers: $unknownContainers")
                appendLine("Redundant diagnostic containers: $redundantContainers")
                appendLine("Align container names with their fully qualified names in `${DiagnosticFactoryToPsiElementMapRenderer::containerFqNames.name}`")
            }
        }
        file.writeToFileUsingSmartPrinterIfFileContentChanged {
            println("internal val diagnosticFactoryToPsiElementMap: Map<KtDiagnosticFactoryN, Class<out PsiElement>> = mapOf(")
            withIndent {
                for ([container, diagnostics] in diagnosticsByContainer) {
                    for (diagnostic in diagnostics) {
                        printEntries(container, diagnostic)
                    }
                }
            }
            println(")")
        }
    }

    private fun SmartPrinter.printEntries(container: String, diagnostic: DiagnosticData) {
        val factory = "$container.${diagnostic.name}"
        val psiType = "${diagnostic.psiType.simpleName}::class.java"
        when (diagnostic) {
            is RegularDiagnosticData -> println("$factory to $psiType,")
            is DeprecationDiagnosticData -> {
                println("$factory.warningFactory to $psiType,")
                println("$factory.errorFactory to $psiType,")
            }
        }
    }
}

abstract class DiagnosticListRenderer {
    abstract fun render(file: File, diagnosticList: DiagnosticList, packageName: String, starImportsToAdd: Set<String>)
}

abstract class DiagnosticList(internal val objectName: String) {
    protected val groups = mutableListOf<AbstractDiagnosticGroup>()
    val allDiagnostics: List<DiagnosticData>
        get() = groups.flatMap { it.diagnostics }
}

abstract class AbstractDiagnosticGroup {
    abstract val diagnostics: List<DiagnosticData>
}

sealed class DiagnosticData {
    abstract val containingObjectName: String
    abstract val name: String
    abstract val psiType: KType
}

data class RegularDiagnosticData(
    override val containingObjectName: String,
    override val name: String,
    override val psiType: KType,
) : DiagnosticData()

data class DeprecationDiagnosticData(
    override val containingObjectName: String,
    override val name: String,
    override val psiType: KType,
) : DiagnosticData()

private val KType.simpleName: String
    get() = (classifier as KClass<*>).simpleName!!

private inline fun File.writeToFileUsingSmartPrinterIfFileContentChanged(block: SmartPrinter.() -> Unit) {
    val newText = buildString { SmartPrinter(this).block() }
    if (!exists() || readText() != newText) writeText(newText)
}

private class SmartPrinter(private val output: Appendable) {
    private var indent = 0

    fun println(line: String): SmartPrinter {
        output.append("    ".repeat(indent)).appendLine(line)
        return this
    }

    inline fun withIndent(block: () -> Unit) {
        indent++
        try {
            block()
        } finally {
            indent--
        }
    }
}
