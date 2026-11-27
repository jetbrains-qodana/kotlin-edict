package org.jetbrains.kotlin.commonizer.utils

import com.intellij.openapi.Disposable
import org.jetbrains.kotlin.config.CommonConfigurationKeys
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.config.CompilerConfigurationKey
import org.jetbrains.kotlin.config.allowKotlinPackage
import org.jetbrains.kotlin.fir.FirElement
import org.jetbrains.kotlin.fir.copy
import org.jetbrains.kotlin.fir.declarations.FirFile
import org.jetbrains.kotlin.fir.declarations.FirNamedFunction
import org.jetbrains.kotlin.fir.visitors.FirVisitorVoid
import org.jetbrains.kotlin.psi
import org.jetbrains.kotlin.test.KotlinTestUtils

fun serializeModuleToMetadata(
    moduleName: String,
    disposable: Disposable,
    firTransformationPhase: PipelinePhase<MetadataFrontendPipelineArtifact, MetadataFrontendPipelineArtifact>? = null,
): Pair<CompilerConfiguration, MetadataInMemorySerializationArtifact> {
    val configuration = KotlinTestUtils.newConfiguration()
    configuration.put(CommonConfigurationKeys.MODULE_NAME, moduleName)
    configuration.allowKotlinPackage = true
    configuration.parserMode = ParserMode.Psi // `TestPatchingFirVisitor` reads test directives from the PSI text of functions, KT-91411

    val configurationArtifact = ConfigurationPipelineArtifact(configuration, disposable)
    val serializationPipeline = MetadataFrontendPipelinePhase thenMaybe firTransformationPhase then MetadataKlibInMemorySerializerPhase
    return configuration to serializationPipeline.executePhase(configurationArtifact)
}

private fun createModule(moduleName: String, parentDisposable: Disposable, isDependencyModule: Boolean) =
    serializeModuleToMetadata(
        moduleName,
        disposable = parentDisposable,
        firTransformationPhase = TestPatchingPipelinePhase.takeIf { !isDependencyModule },
    )

object TestPatchingPipelinePhase : PipelinePhase<MetadataFrontendPipelineArtifact, MetadataFrontendPipelineArtifact>() {
    override fun executePhase(input: MetadataFrontendPipelineArtifact) = input.also {
        for (output in input.frontendOutput.outputs) {
            for (firFile in output.fir) {
                firFile.accept(TestPatchingFirVisitor)
            }
        }
    }
}

private object TestPatchingFirVisitor : FirVisitorVoid() {
    override fun visitElement(element: FirElement) {
        element.acceptChildren(this)
    }

    override fun visitNamedFunction(namedFunction: FirNamedFunction) {
        val comment = namedFunction.source.psi?.text?.lineSequence()?.firstOrNull()?.takeIf { it.startsWith("//") }
            ?: return
        val (key, value) = comment.substringAfter("//").split('=', limit = 2).takeIf { it.size == 2 }?.map { it.trim() }
            ?: return

        if (key == "hasStableParameterNames" && !value.toBoolean()) {
            namedFunction.replaceStatus(namedFunction.status.copy(hasStableParameterNames = false))
        }
        namedFunction.acceptChildren(this)
    }
}

private enum class ParserMode(val treeBased: Boolean) {
    Psi(treeBased = false), LightTree(treeBased = true), KmpTree(treeBased = true),
}

private val PARSER_MODE = CompilerConfigurationKey.create<ParserMode>("parser mode")
private var CompilerConfiguration.parserMode: ParserMode
    get() = get(PARSER_MODE, ParserMode.LightTree)
    set(value) { put(PARSER_MODE, value) }

abstract class PipelinePhase<Input, Output> {
    abstract fun executePhase(input: Input): Output
}

private infix fun <Input, Output, Result> PipelinePhase<Input, Output>.then(
    next: PipelinePhase<Output, Result>,
): PipelinePhase<Input, Result> = object : PipelinePhase<Input, Result>() {
    override fun executePhase(input: Input): Result = next.executePhase(this@then.executePhase(input))
}

private infix fun <Input, Output> PipelinePhase<Input, Output>.thenMaybe(
    other: PipelinePhase<Output, Output>?,
): PipelinePhase<Input, Output> = if (other == null) this else this then other

private data class ConfigurationPipelineArtifact(val configuration: CompilerConfiguration, val rootDisposable: Disposable)
data class ModuleCompilerAnalyzedOutput(val fir: List<FirFile>)
data class AllModulesFrontendOutput(val outputs: List<ModuleCompilerAnalyzedOutput>)
data class MetadataFrontendPipelineArtifact(val frontendOutput: AllModulesFrontendOutput, val configuration: CompilerConfiguration)
class MetadataInMemorySerializationArtifact(val configuration: CompilerConfiguration)

private object MetadataFrontendPipelinePhase : PipelinePhase<ConfigurationPipelineArtifact, MetadataFrontendPipelineArtifact>() {
    override fun executePhase(input: ConfigurationPipelineArtifact): MetadataFrontendPipelineArtifact {
        val configuration = input.configuration
        val parserMode = configuration.parserMode
        val firFiles = if (parserMode.treeBased) buildFirViaLightTree() else buildFirFromKtFiles()
        return MetadataFrontendPipelineArtifact(AllModulesFrontendOutput(listOf(ModuleCompilerAnalyzedOutput(firFiles))), configuration)
    }

    private fun buildFirViaLightTree(): List<FirFile> = error("Frontend stub")
    private fun buildFirFromKtFiles(): List<FirFile> = error("Frontend stub")
}

private object MetadataKlibInMemorySerializerPhase : PipelinePhase<MetadataFrontendPipelineArtifact, MetadataInMemorySerializationArtifact>() {
    override fun executePhase(input: MetadataFrontendPipelineArtifact) = MetadataInMemorySerializationArtifact(input.configuration)
}
