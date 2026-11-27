package org.jetbrains.kotlin.android.tests

import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.io.FileUtil
import org.jetbrains.kotlin.cli.common.config.addKotlinSourceRoots
import org.jetbrains.kotlin.cli.common.disposeRootInWriteAction
import org.jetbrains.kotlin.cli.common.messages.MessageCollectorImpl
import org.jetbrains.kotlin.cli.common.moduleChunk
import org.jetbrains.kotlin.cli.common.modules.*
import org.jetbrains.kotlin.cli.jvm.config.addJvmClasspathRoot
import org.jetbrains.kotlin.cli.parseTreeKind
import org.jetbrains.kotlin.cli.pipeline.*
import org.jetbrains.kotlin.cli.pipeline.jvm.JvmFrontendPipelinePhase
import org.jetbrains.kotlin.codegen.forTestCompile.ForTestCompileRuntime
import org.jetbrains.kotlin.config.*
import org.jetbrains.kotlin.diagnostics.impl.DiagnosticsCollectorImpl
import java.io.File

class CodegenTestsOnAndroidGenerator private constructor(private val pathManager: PathManager) {
    @OptIn(MessageCollectorAccess::class)
    internal fun compile(test: AndroidPlannedTest) {
        if (test.testFiles.isEmpty()) return
        val outputDir = File(pathManager.getOutputForCompiledFiles(test.flavorName))
        val messageCollector = MessageCollectorImpl()
        val configuration = test.configuration.apply {
            put(CommonConfigurationKeys.MODULE_NAME, test.moduleName)
            addJvmClasspathRoot(ForTestCompileRuntime.runtimeJarForTests())
            addJvmClasspathRoot(ForTestCompileRuntime.kotlinTestJarForTests())
            moduleChunk = ModuleChunk(listOf(ModuleBuilder(name = test.moduleName, outputDir = outputDir.path, type = "android-test-module")))
            addKotlinSourceRoots(writePatchedSources(test).map { it.path })
            parserMode = ParserMode.LightTree // TODO: replace with `require(parserMode.treeBased)` once KT-86283 is fixed.
            dontSortSourceFiles = true
            this.messageCollector = messageCollector
        }
        val disposable = Disposer.newDisposable("Disposable for ${CodegenTestsOnAndroidGenerator::class.qualifiedName}.compile")
        try {
            val input = ConfigurationPipelineArtifact(configuration, disposable).withNewDiagnosticCollector(DiagnosticsCollectorImpl())
            JvmFrontendPipelinePhase.executePhaseIsolatedWithActions(input)
        } finally {
            disposeRootInWriteAction(disposable)
        }
    }

    private val patchedSourcesRoot: File by lazy {
        FileUtil.createTempDirectory("android-test-sources", "", true).canonicalFile
    }

    private fun writePatchedSources(test: AndroidPlannedTest): List<File> {
        val testSourcesDir = File(patchedSourcesRoot, test.moduleName)
        return test.testFiles.map { testFile ->
            File(testSourcesDir, testFile.name).also { file ->
                file.parentFile.mkdirs()
                file.writeText(testFile.content)
            }
        }
    }
}

internal data class AndroidPlannedTest(
    val testFiles: List<TestClassInfo>,
    val flavorName: String,
    val configuration: CompilerConfiguration,
    val moduleName: String,
)

@OptIn(org.jetbrains.kotlin.test.TestInfrastructureInternals::class)
internal fun planAndroidTest(
    provider: org.jetbrains.kotlin.test.services.CompilerConfigurationProviderImpl,
    module: org.jetbrains.kotlin.test.model.TestModule,
    testFiles: List<TestClassInfo>,
    flavorName: String,
    moduleName: String,
): AndroidPlannedTest = AndroidPlannedTest(
    testFiles, flavorName,
    provider.createCompilerConfiguration(module, org.jetbrains.kotlin.test.services.CompilationStage.FIRST).copy(),
    moduleName,
)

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
