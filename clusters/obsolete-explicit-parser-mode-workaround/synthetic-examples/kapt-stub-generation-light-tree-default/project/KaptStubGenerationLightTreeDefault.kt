package org.jetbrains.kotlin.kapt

import com.intellij.openapi.Disposable
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import org.jetbrains.kotlin.cli.*
import org.jetbrains.kotlin.cli.common.*
import org.jetbrains.kotlin.cli.common.modules.ModuleChunk
import org.jetbrains.kotlin.cli.jvm.config.*
import org.jetbrains.kotlin.cli.pipeline.jvm.JvmFrontendPipelineArtifact
import org.jetbrains.kotlin.config.*
import org.jetbrains.kotlin.fir.builder.FirSyntaxErrors
import org.jetbrains.kotlin.kapt.base.*
import org.jetbrains.kotlin.kapt.base.util.KaptLogger
import org.jetbrains.kotlin.kapt.stubs.KaptStubConverter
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
            KaptFlag.VERBOSE in optionsBuilder.flags, KaptFlag.INFO_AS_WARNINGS in optionsBuilder.flags, configuration,
        )
        optionsBuilder.apply {
            projectBaseDir = projectBaseDir ?: project.basePath?.let(::File)
            val contentRoots = configuration.contentRoots
            compileClasspath.addAll(contentRoots.filterIsInstance<JvmClasspathRoot>().map { it.file })
            compileClasspath.addAll(contentRoots.filterIsInstance<JvmModulePathRoot>().map { it.file })
            javaSourceRoots.addAll(contentRoots.filterIsInstance<JavaSourceRoot>().map { it.file })
            classesOutputDir = classesOutputDir ?: configuration.outputDirectory
        }
        optionsBuilder.checkOptions(logger, configuration)?.let { return it }
        options = optionsBuilder.build()
        if (options[KaptFlag.VERBOSE]) logger.info(options.logString())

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

    private fun contextForStubGeneration(disposable: Disposable, configuration: CompilerConfiguration): KaptContextForStubGeneration? {
        configuration.moduleChunk = ModuleChunk(configuration.modules)
        return compileForStubGeneration(disposable, configuration, options, logger, withJdk = false,
            onFrontendOutput = ::checkForSyntaxErrorsAndReport)
    }

    private fun checkForSyntaxErrorsAndReport(frontendOutput: JvmFrontendPipelineArtifact): Boolean {
        var reported = false
        val configuration = frontendOutput.configuration
        org.jetbrains.kotlin.cli.common.fir.FirDiagnosticsCompilerResultsReporter.reportByFile(configuration.diagnosticsCollector) { diagnostic, location ->
            if (diagnostic.factory == FirSyntaxErrors.SYNTAX) {
                org.jetbrains.kotlin.cli.common.fir.FirDiagnosticsCompilerResultsReporter.reportDiagnosticToConfiguration(
                    diagnostic, location, logger.configuration, configuration.renderDiagnosticInternalName,
                )
                reported = true
            }
        }
        return reported
    }

    private fun generateKotlinSourceStubs(kaptContext: KaptContextForStubGeneration) {
        KaptStubConverter.create(kaptContext, generateNonExistentClass = true).convert()
    }

    private fun KaptOptions.Builder.checkOptions(logger: KaptLogger, configuration: CompilerConfiguration): Boolean? {
        if (classesOutputDir == null && configuration.outputJar != null) return false
        if (processingClasspath.isEmpty()) return true
        if (sourcesOutputDir == null || classesOutputDir == null || stubsOutputDir == null) return false
        if (!Kapt.checkJavacComponentsAccess(logger)) return false
        return null
    }
}

abstract class FirAnalysisHandlerExtension {
    abstract fun isApplicable(configuration: CompilerConfiguration): Boolean
    abstract fun doAnalysis(project: Project, configuration: CompilerConfiguration): Boolean
}

private enum class ParserMode(val treeBased: Boolean) {
    Psi(treeBased = false), LightTree(treeBased = true), KmpTree(treeBased = true)
}

private var CompilerConfiguration.parserMode: ParserMode
    get() = when (parseTreeKind) {
        org.jetbrains.kotlin.syntax.PsiParseTreeKind -> ParserMode.Psi
        org.jetbrains.kotlin.syntax.KmpParseTreeKind -> ParserMode.KmpTree
        else -> ParserMode.LightTree
    }
    set(value) {
        parseTreeKind = when (value) {
            ParserMode.Psi -> org.jetbrains.kotlin.syntax.PsiParseTreeKind
            ParserMode.LightTree -> org.jetbrains.kotlin.syntax.LightTreeParseTreeKind
            ParserMode.KmpTree -> org.jetbrains.kotlin.syntax.KmpParseTreeKind
        }
    }
