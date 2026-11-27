package org.jetbrains.kotlin.kapt

import com.intellij.openapi.Disposable
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.cli.common.*
import org.jetbrains.kotlin.cli.common.modules.ModuleChunk
import org.jetbrains.kotlin.cli.registerExtensionStorage
import org.jetbrains.kotlin.config.*
import org.jetbrains.kotlin.kapt.base.*
import org.jetbrains.kotlin.kapt.base.util.KaptLogger
import org.jetbrains.kotlin.kapt.util.CompilerConfigurationBackedKaptLogger
import java.io.File

open class FirKaptAnalysisHandlerExtension(
    private val kaptLogger: CompilerConfigurationBackedKaptLogger? = null,
) : FirAnalysisHandlerExtension() {
    lateinit var logger: CompilerConfigurationBackedKaptLogger
    lateinit var options: KaptOptions

    override fun isApplicable(configuration: CompilerConfiguration): Boolean =
        configuration[KAPT_OPTIONS] != null && !configuration.skipBodies

    override fun doAnalysis(project: Project, configuration: CompilerConfiguration): Boolean {
        val optionsBuilder = configuration[KAPT_OPTIONS]!!
        logger = kaptLogger ?: CompilerConfigurationBackedKaptLogger(
            KaptFlag.VERBOSE in optionsBuilder.flags,
            KaptFlag.INFO_AS_WARNINGS in optionsBuilder.flags,
            configuration,
        )
        optionsBuilder.projectBaseDir = optionsBuilder.projectBaseDir ?: project.basePath?.let(::File)
        optionsBuilder.checkOptions(logger, configuration)?.let { return it }
        options = optionsBuilder.build()
        if (options.mode.generateStubs) {
            val updatedConfiguration = configuration.copy().apply {
                skipBodies = true
                parserMode = ParserMode.LightTree // TODO: replace with `require(parserMode.treeBased)` once KT-86283 is fixed.
                @OptIn(CompilerConfiguration.Internals::class)
                registerExtensionStorage()
            }
            val disposable = Disposer.newDisposable("K2KaptSession.project")
            try {
                contextForStubGeneration(disposable, updatedConfiguration)?.use(::generateKotlinSourceStubs)
            } finally {
                disposeRootInWriteAction(disposable)
            }
        }
        return true
    }

    private fun KaptOptions.Builder.checkOptions(logger: KaptLogger, configuration: CompilerConfiguration): Boolean? =
        error("Option validation stub")

    private fun contextForStubGeneration(disposable: Disposable, configuration: CompilerConfiguration): KaptContextForStubGeneration? {
        configuration.moduleChunk = ModuleChunk(configuration.modules)
        return compileForStubGeneration(disposable, configuration)
    }

    private fun generateKotlinSourceStubs(context: KaptContextForStubGeneration): Unit = error("Stub writer omitted")
}

abstract class FirAnalysisHandlerExtension {
    abstract fun isApplicable(configuration: CompilerConfiguration): Boolean
    abstract fun doAnalysis(project: Project, configuration: CompilerConfiguration): Boolean
}

private fun compileForStubGeneration(disposable: Disposable, configuration: CompilerConfiguration): KaptContextForStubGeneration? =
    when (configuration.parserMode.treeBased) {
        true -> buildFirViaLightTree(disposable, configuration)
        false -> buildFirFromKtFiles(disposable, configuration)
    }

private fun buildFirViaLightTree(disposable: Disposable, configuration: CompilerConfiguration): KaptContextForStubGeneration? =
    error("Frontend stub")
private fun buildFirFromKtFiles(disposable: Disposable, configuration: CompilerConfiguration): KaptContextForStubGeneration? =
    error("Frontend stub")

private enum class ParserMode(val treeBased: Boolean) {
    Psi(treeBased = false), LightTree(treeBased = true), KmpTree(treeBased = true),
}

private val PARSER_MODE = CompilerConfigurationKey.create<ParserMode>("parser mode")
private var CompilerConfiguration.parserMode: ParserMode
    get() = get(PARSER_MODE, ParserMode.LightTree)
    set(value) { put(PARSER_MODE, value) }
