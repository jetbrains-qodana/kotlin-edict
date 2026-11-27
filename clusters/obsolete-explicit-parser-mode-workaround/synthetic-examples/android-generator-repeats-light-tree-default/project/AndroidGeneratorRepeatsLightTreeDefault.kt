package org.jetbrains.kotlin.android.tests

import org.jetbrains.kotlin.cli.common.config.addKotlinSourceRoots
import org.jetbrains.kotlin.cli.common.messages.MessageCollectorImpl
import org.jetbrains.kotlin.cli.common.moduleChunk
import org.jetbrains.kotlin.cli.common.modules.ModuleBuilder
import org.jetbrains.kotlin.cli.common.modules.ModuleChunk
import org.jetbrains.kotlin.config.*
import java.io.File

class CodegenTestsOnAndroidGenerator private constructor(private val pathManager: PathManager) {
    @OptIn(MessageCollectorAccess::class)
    internal fun compile(test: AndroidPlannedTest) {
        if (test.testFiles.isEmpty()) return
        val outputDir = File(pathManager.getOutputForCompiledFiles(test.flavorName))
        val messageCollector = MessageCollectorImpl()
        val configuration = test.configuration.apply {
            put(CommonConfigurationKeys.MODULE_NAME, test.moduleName)
            parserMode = ParserMode.LightTree // TODO: replace with `require(parserMode.treeBased)` once KT-86283 is fixed.
            moduleChunk = ModuleChunk(
                listOf(ModuleBuilder(name = test.moduleName, outputDir = outputDir.path, type = "android-test-module"))
            )
            addKotlinSourceRoots(writePatchedSources(test).map { it.path })
            dontSortSourceFiles = true
            this.messageCollector = messageCollector
        }
        runCompilationPipeline(configuration)
    }

    private fun writePatchedSources(test: AndroidPlannedTest): List<File> = error("Source writer stub for ${test.moduleName}")

    private fun runCompilationPipeline(configuration: CompilerConfiguration) {
        JvmFrontendPipelinePhase.executePhase(configuration)
    }
}

private object JvmFrontendPipelinePhase {
    fun executePhase(configuration: CompilerConfiguration) {
        when (configuration.parserMode.treeBased) {
            true -> buildFirViaLightTree()
            false -> buildFirFromKtFiles()
        }
    }

    private fun buildFirViaLightTree(): Unit = error("Frontend stub")
    private fun buildFirFromKtFiles(): Unit = error("Frontend stub")
}

private enum class ParserMode(val treeBased: Boolean) {
    Psi(treeBased = false), LightTree(treeBased = true), KmpTree(treeBased = true),
}

private val PARSER_MODE = CompilerConfigurationKey.create<ParserMode>("parser mode")
private var CompilerConfiguration.parserMode: ParserMode
    get() = get(PARSER_MODE, ParserMode.LightTree)
    set(value) { put(PARSER_MODE, value) }
