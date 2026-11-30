package org.jetbrains.kotlin.cli.jklib

internal fun <F> prepareJKlibSessions(
    files: List<F>,
    configuration: CompilerConfiguration,
    metadataCompilationMode: Boolean,
    isCommonSource: (F) -> Boolean,
    fileBelongsToModule: (F, String) -> Boolean,
): List<SessionWithSources<F>> {
    return SessionConstructionUtils.prepareSessions(
        files,
        configuration,
        metadataCompilationMode,
        isCommonSource,
        isScript = { false },
        fileBelongsToModule,
    )
}

object JKlibFrontendPipelinePhase : PipelinePhase<ConfigurationPipelineArtifact, JKlibFrontendPipelineArtifact>(
    name = "JKlibFrontendPipelinePhase",
) {
    override fun executePhase(input: ConfigurationPipelineArtifact): JKlibFrontendPipelineArtifact? {
        val configuration = input.configuration
        val rootDisposable = input.rootDisposable
        val projectEnvironment = JvmFrontendPipelinePhase.createProjectEnvironment(configuration, rootDisposable)
        val groupedSources = collectSources(configuration, projectEnvironment)
        if (groupedSources.isEmpty() && !configuration.allowNoSourceFiles) return null
        val sourceFiles = groupedSources.commonSources + groupedSources.platformSources

        val sessionsWithSources = prepareJKlibSessions(
            sourceFiles,
            configuration,
            metadataCompilationMode = false,
            isCommonSource = groupedSources::isCommonSource,
            fileBelongsToModule = groupedSources::fileBelongsToModule,
        )
        val outputs = sessionsWithSources.map { (session, files) -> buildResolveAndCheckFir(session, files, configuration) }
        return JKlibFrontendPipelineArtifact(AllModulesFrontendOutput(outputs), configuration)
    }
}

data class GroupedKtSources(
    val platformSources: Collection<KtSourceFile>,
    val commonSources: Collection<KtSourceFile>,
    val sourcesByModuleName: Map<String, Set<KtSourceFile>>,
) {
    fun isEmpty(): Boolean = platformSources.isEmpty() && commonSources.isEmpty()

    fun isCommonSource(file: KtSourceFile): Boolean {
        return file in commonSources
    }

    fun fileBelongsToModule(file: KtSourceFile, moduleName: String): Boolean {
        return sourcesByModuleName[moduleName]?.contains(file) == true
    }
}

object SessionConstructionUtils {
    fun <F> prepareSessions(
        files: List<F>,
        configuration: CompilerConfiguration,
        metadataCompilationMode: Boolean,
        isCommonSource: (F) -> Boolean,
        isScript: (F) -> Boolean,
        fileBelongsToModule: (F, String) -> Boolean,
    ): List<SessionWithSources<F>> = TODO()
}

interface KtSourceFile
interface Disposable
class FirSession
class VfsBasedProjectEnvironment
class CompilerConfiguration
val CompilerConfiguration.allowNoSourceFiles: Boolean get() = TODO()

data class SessionWithSources<F>(val session: FirSession, val files: List<F>)

abstract class PipelineArtifact {
    abstract val configuration: CompilerConfiguration
}

abstract class PipelinePhase<I : PipelineArtifact, O : PipelineArtifact>(name: String) {
    abstract fun executePhase(input: I): O?
}

data class ConfigurationPipelineArtifact(
    override val configuration: CompilerConfiguration,
    val rootDisposable: Disposable,
) : PipelineArtifact()

abstract class FrontendPipelineArtifact : PipelineArtifact() {
    abstract val frontendOutput: AllModulesFrontendOutput
}

data class JKlibFrontendPipelineArtifact(
    override val frontendOutput: AllModulesFrontendOutput,
    override val configuration: CompilerConfiguration,
) : FrontendPipelineArtifact()

@JvmInline
value class AllModulesFrontendOutput(val outputs: List<SingleModuleFrontendOutput>)

class SingleModuleFrontendOutput

object JvmFrontendPipelinePhase {
    fun createProjectEnvironment(
        configuration: CompilerConfiguration,
        parentDisposable: Disposable,
    ): VfsBasedProjectEnvironment = TODO()
}

fun collectSources(
    compilerConfiguration: CompilerConfiguration,
    projectEnvironment: VfsBasedProjectEnvironment,
): GroupedKtSources = TODO()

fun buildResolveAndCheckFir(
    session: FirSession,
    files: List<KtSourceFile>,
    configuration: CompilerConfiguration,
): SingleModuleFrontendOutput = TODO()
