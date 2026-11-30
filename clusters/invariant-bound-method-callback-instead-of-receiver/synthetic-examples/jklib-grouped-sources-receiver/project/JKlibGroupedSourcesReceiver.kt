internal fun prepareJKlibSessions(
    projectEnvironment: VfsBasedProjectEnvironment,
    sources: GroupedKtSources,
    configuration: CompilerConfiguration,
    rootModuleName: Name,
    resolvedLibraries: List<KotlinLibrary>,
    libraryList: DependencyListForCliModule,
    extensionRegistrars: List<FirExtensionRegistrar>,
    metadataCompilationMode: Boolean,
    librariesClasspath: JvmClasspath,
): List<SessionWithSources> = SessionConstructionUtils.prepareSessions(
    sources,
    configuration,
    rootModuleName,
    metadataCompilationMode,
    createSeparateSessionForScripts = false,
    createSourceSession = { moduleData, kmpModuleKind, sessionConfigurator ->
        FirJKlibSessionFactory.createSourceSession(moduleData, projectEnvironment, kmpModuleKind, sessionConfigurator)
    },
)

internal fun prepareFrontendSessions(
    projectEnvironment: VfsBasedProjectEnvironment,
    configuration: CompilerConfiguration,
    rootModuleName: Name,
    resolvedLibraries: List<KotlinLibrary>,
    libraryList: DependencyListForCliModule,
    extensionRegistrars: List<FirExtensionRegistrar>,
    librariesClasspath: JvmClasspath,
): List<SessionWithSources> {
    val groupedSources = collectSources(configuration, projectEnvironment)
    return prepareJKlibSessions(
        projectEnvironment, groupedSources, configuration, rootModuleName, resolvedLibraries,
        libraryList, extensionRegistrars, metadataCompilationMode = false, librariesClasspath = librariesClasspath,
    )
}

data class GroupedKtSources(
    val platformSources: Collection<KtSourceFile>,
    val commonSources: Collection<KtSourceFile>,
    val sourcesByModuleName: Map<String, Set<KtSourceFile>>,
) {
    fun isCommonSource(file: KtSourceFile): Boolean = file in commonSources
    fun fileBelongsToModule(file: KtSourceFile, moduleName: String): Boolean = sourcesByModuleName[moduleName]?.contains(file) == true
}

object SessionConstructionUtils {
    fun prepareSessions(
        sources: GroupedKtSources,
        configuration: CompilerConfiguration,
        rootModuleName: Name,
        metadataCompilationMode: Boolean,
        createSeparateSessionForScripts: Boolean,
        createSourceSession: FirSessionProducer,
    ): List<SessionWithSources> {
        val allFiles = sources.commonSources + sources.platformSources
        val hmppModuleStructure = configuration.hmppModuleStructure
        fun createSession(moduleData: FirModuleData, kind: KmpModuleKind, files: List<KtSourceFile>): SessionWithSources =
            SessionWithSources(createSourceSession.createSession(moduleData, kind) {}, files)

        return when {
            metadataCompilationMode || !configuration.isMppEnabled -> listOf(
                createSession(FirModuleData(rootModuleName), KmpModuleKind.SingleModule, allFiles),
            )
            hmppModuleStructure == null -> {
                val (commonFiles, platformFiles) = allFiles.partition { sources.isCommonSource(it) }
                listOf(
                    createSession(FirModuleData(rootModuleName), KmpModuleKind.NonLeafRegularModule, commonFiles),
                    createSession(FirModuleData(rootModuleName), KmpModuleKind.LeafRegularModule, platformFiles),
                )
            }
            else -> hmppModuleStructure.modules.mapIndexed { index, module ->
                val moduleFiles = allFiles.filter { sources.fileBelongsToModule(it, module.name) }
                val kind = if (index == hmppModuleStructure.modules.lastIndex) KmpModuleKind.LeafRegularModule else KmpModuleKind.NonLeafRegularModule
                createSession(module.moduleData, kind, moduleFiles)
            }
        }
    }
}

fun interface FirSessionProducer {
    fun createSession(moduleData: FirModuleData, kmpModuleKind: KmpModuleKind, sessionConfigurator: FirSessionConfigurator.() -> Unit): FirSession
}

object FirJKlibSessionFactory {
    fun createSourceSession(
        moduleData: FirModuleData,
        projectEnvironment: VfsBasedProjectEnvironment,
        kmpModuleKind: KmpModuleKind,
        init: FirSessionConfigurator.() -> Unit,
    ): FirSession = TODO()
}

private fun collectSources(configuration: CompilerConfiguration, projectEnvironment: VfsBasedProjectEnvironment): GroupedKtSources = TODO()

class CompilerConfiguration(val isMppEnabled: Boolean, val hmppModuleStructure: HmppCliModuleStructure?)
class HmppCliModuleStructure(val modules: List<HmppCliModule>)
class HmppCliModule(val name: String, val moduleData: FirModuleData)
data class SessionWithSources(val session: FirSession, val files: List<KtSourceFile>)
class FirModuleData(val name: Name)
class FirSession
class FirSessionConfigurator
class Name
class VfsBasedProjectEnvironment
class DependencyListForCliModule
abstract class FirExtensionRegistrar
interface KotlinLibrary
interface KtSourceFile
interface JvmClasspath

enum class KmpModuleKind { SingleModule, NonLeafRegularModule, LeafRegularModule }
