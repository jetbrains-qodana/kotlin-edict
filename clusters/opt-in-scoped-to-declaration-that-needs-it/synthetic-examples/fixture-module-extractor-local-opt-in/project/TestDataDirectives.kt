package edict.examples.fixturemoduleextractor

import java.io.File
import kotlin.reflect.KClass

@RequiresOptIn
annotation class TestInfrastructureInternals

interface TestService
class TestServices {
    private val services = mutableMapOf<KClass<out TestService>, TestService>()

    fun register(kClass: KClass<out TestService>, service: TestService) {
        services[kClass] = service
    }
}

data class KotlinTestInfo(
    val className: String,
    val methodName: String,
    val tags: Set<String>,
    val enforcedHostTarget: Boolean = false,
) : TestService

interface ServicesAndDirectivesContainer
abstract class AdditionalSourceProvider(val testServices: TestServices) : ServicesAndDirectivesContainer
abstract class AbstractEnvironmentConfigurator : ServicesAndDirectivesContainer
class DefaultsProvider : TestService

@TestInfrastructureInternals
abstract class ModuleStructureTransformer {
    abstract fun transformModuleStructure(moduleStructure: TestModuleStructure, defaultsProvider: DefaultsProvider): TestModuleStructure
}

abstract class DirectivesContainer
abstract class SimpleDirectivesContainer : DirectivesContainer()
class ComposedDirectivesContainer(private val containers: Collection<DirectivesContainer>) : DirectivesContainer() {
    constructor(vararg containers: DirectivesContainer) : this(containers.toList())
}

object ModuleStructureDirectives : SimpleDirectivesContainer()
object LanguageSettingsDirectives : SimpleDirectivesContainer()
class ValueDirective<T : Any>
class RegisteredDirectives
fun <T : Any> RegisteredDirectives.singleOrZeroValue(directive: ValueDirective<T>): T? = TODO()

enum class KdAnalyzerPlatform { JVM, JS, WASM_JS, WASM_WASI, NATIVE, COMMON }
private object KdmTestDirectives : SimpleDirectivesContainer() {
    val PLATFORM = ValueDirective<KdAnalyzerPlatform>()
}

class TestFile(val relativePath: String, val originalContent: String)
class DependencyDescription(val dependencyModule: TestModule)
class TestModule(
    val name: String,
    val directives: RegisteredDirectives,
    val dependsOnDependencies: List<DependencyDescription>,
    val files: List<TestFile>,
)

abstract class TestModuleStructure : TestService {
    abstract val modules: List<TestModule>
}

abstract class ModuleStructureExtractor @OptIn(TestInfrastructureInternals::class) constructor(
    protected val testServices: TestServices,
    protected val additionalSourceProviders: List<AdditionalSourceProvider>,
    protected val moduleStructureTransformers: List<ModuleStructureTransformer>,
) {
    abstract fun splitTestDataByModules(testDataFileName: String, directivesContainer: DirectivesContainer): TestModuleStructure
}

@OptIn(TestInfrastructureInternals::class)
class ModuleStructureExtractorImpl(
    testServices: TestServices,
    additionalSourceProviders: List<AdditionalSourceProvider>,
    moduleStructureTransformers: List<ModuleStructureTransformer>,
    private val environmentConfigurators: List<AbstractEnvironmentConfigurator>,
) : ModuleStructureExtractor(testServices, additionalSourceProviders, moduleStructureTransformers) {
    override fun splitTestDataByModules(testDataFileName: String, directivesContainer: DirectivesContainer): TestModuleStructure = TODO()
}

class RegisteredDirectivesParser {
    companion object {
        fun parseDirective(line: String): RawDirective? = TODO()
    }

    data class RawDirective(val name: String, val values: List<String>?, val rawValue: String?)
}

internal data class TestDataModule(
    val name: String,
    val platform: KdAnalyzerPlatform,
    val dependsOn: Set<String>,
    val files: Map<String, String>,
)

internal fun parseTestDataModules(testDataFile: File): List<TestDataModule> {
    val services = TestServices().apply {
        register(KotlinTestInfo::class, KotlinTestInfo("KdmAnalyzer", testDataFile.nameWithoutExtension, emptySet()))
    }

    @OptIn(TestInfrastructureInternals::class)
    val structure = ModuleStructureExtractorImpl(
        services,
        additionalSourceProviders = emptyList(),
        moduleStructureTransformers = emptyList(),
        environmentConfigurators = emptyList(),
    ).splitTestDataByModules(
        testDataFile.canonicalPath,
        ComposedDirectivesContainer(ModuleStructureDirectives, LanguageSettingsDirectives, KdmTestDirectives),
    )
    return structure.modules.map { module ->
        TestDataModule(
            name = module.name,
            platform = module.directives.singleOrZeroValue(KdmTestDirectives.PLATFORM) ?: KdAnalyzerPlatform.JVM,
            dependsOn = module.dependsOnDependencies.mapTo(linkedSetOf()) { it.dependencyModule.name },
            files = module.files.associate { file ->
                val lines = file.originalContent.lines()
                val headerEnd = lines.indexOfLast {
                    RegisteredDirectivesParser.parseDirective(it)?.name in setOf("MODULE", "PLATFORM", "FILE")
                }
                file.relativePath to lines.drop(headerEnd + 1).joinToString("\n")
            },
        )
    }
}
