package org.jetbrains.kotlin.commonizer.utils

import com.intellij.openapi.Disposable
import org.jetbrains.kotlin.backend.common.phaser.then
import org.jetbrains.kotlin.cli.common.*
import org.jetbrains.kotlin.cli.common.config.KotlinSourceRoot
import org.jetbrains.kotlin.cli.parseTreeKind
import org.jetbrains.kotlin.cli.pipeline.*
import org.jetbrains.kotlin.cli.pipeline.metadata.*
import org.jetbrains.kotlin.config.*
import org.jetbrains.kotlin.config.phaser.*
import org.jetbrains.kotlin.fir.FirElement
import org.jetbrains.kotlin.fir.copy
import org.jetbrains.kotlin.fir.declarations.FirNamedFunction
import org.jetbrains.kotlin.fir.visitors.FirVisitorVoid
import org.jetbrains.kotlin.platform.TargetPlatform
import org.jetbrains.kotlin.platform.jvm.JvmPlatforms
import org.jetbrains.kotlin.psi
import org.jetbrains.kotlin.syntax.*
import org.jetbrains.kotlin.test.KotlinTestUtils
import java.io.File

fun serializeModuleToMetadata(
    moduleName: String,
    moduleRoot: File,
    targetPlatform: TargetPlatform,
    disposable: Disposable,
    firTransformationPhase: PipelinePhase<MetadataFrontendPipelineArtifact, MetadataFrontendPipelineArtifact>? = null,
): Pair<CompilerConfiguration, MetadataInMemorySerializationArtifact> {
    val configuration = KotlinTestUtils.newConfiguration()
    configuration.put(CommonConfigurationKeys.MODULE_NAME, moduleName)
    configuration.parserMode = ParserMode.Psi // `TestPatchingFirVisitor` reads test directives from the PSI text of functions, KT-91411
    configuration.targetPlatform = targetPlatform
    configuration.contentRoots += moduleRoot.walkTopDown()
        .filter { it.isFile }
        .map { KotlinSourceRoot(it.path, isCommon = true, hmppModuleName = null) }
        .toList()
    val performanceManager = createPerformanceManagerFor(JvmPlatforms.unspecifiedJvmPlatform)
    val configurationArtifact = ConfigurationPipelineArtifact(configuration, disposable)
    val serializationPipeline = MetadataFrontendPipelinePhase thenMaybe firTransformationPhase then MetadataKlibInMemorySerializerPhase
    return configuration to serializationPipeline.invokeToplevel(PhaseConfig(), PipelineContext(performanceManager, kaptMode = false), configurationArtifact)
}

fun serializeTestModule(
    moduleName: String, moduleRoot: File, targetPlatform: TargetPlatform, disposable: Disposable, isDependencyModule: Boolean,
) = serializeModuleToMetadata(moduleName, moduleRoot, targetPlatform, disposable,
    firTransformationPhase = TestPatchingPipelinePhase.takeIf { !isDependencyModule })

private object TestPatchingPipelinePhase : PipelinePhase<MetadataFrontendPipelineArtifact, MetadataFrontendPipelineArtifact>(
    name = "TestPatchingPipelinePhase",
) {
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

private infix fun <Context : LoggingContext, Input, Output> CompilerPhase<Context, Input, Output>.thenMaybe(
    other: CompilerPhase<Context, Output, Output>?,
): CompilerPhase<Context, Input, Output> = if (other == null) this else this then other

private enum class ParserMode(val treeBased: Boolean) {
    Psi(treeBased = false), LightTree(treeBased = true), KmpTree(treeBased = true)
}

private var CompilerConfiguration.parserMode: ParserMode
    get() = when (parseTreeKind) {
        PsiParseTreeKind -> ParserMode.Psi
        KmpParseTreeKind -> ParserMode.KmpTree
        else -> ParserMode.LightTree
    }
    set(value) {
        parseTreeKind = when (value) {
            ParserMode.Psi -> PsiParseTreeKind
            ParserMode.LightTree -> LightTreeParseTreeKind
            ParserMode.KmpTree -> KmpParseTreeKind
        }
    }
