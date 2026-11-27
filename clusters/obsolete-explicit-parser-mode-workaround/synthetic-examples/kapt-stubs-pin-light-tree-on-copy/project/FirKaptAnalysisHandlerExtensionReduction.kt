open class FirKaptAnalysisHandlerExtension(
    private val kaptLogger: CompilerConfigurationBackedKaptLogger? = null,
) : FirAnalysisHandlerExtension() {
    lateinit var options: KaptOptions

    override fun isApplicable(configuration: CompilerConfiguration): Boolean {
        return configuration[KAPT_OPTIONS] != null && !configuration.skipBodies
    }

    override fun doAnalysis(project: Project, configuration: CompilerConfiguration): Boolean {
        val optionsBuilder = configuration[KAPT_OPTIONS]!!
        options = optionsBuilder.build()
        if (options.mode.generateStubs) {
            val updatedConfiguration = configuration.copy().apply {
                skipBodies = true
                parserMode = ParserMode.LightTree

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

    private fun contextForStubGeneration(disposable: Disposable, configuration: CompilerConfiguration): KaptContextForStubGeneration? =
        KaptContextForStubGeneration(configuration)

    private fun generateKotlinSourceStubs(kaptContext: KaptContextForStubGeneration) = Unit
}

abstract class FirAnalysisHandlerExtension {
    abstract fun isApplicable(configuration: CompilerConfiguration): Boolean
    abstract fun doAnalysis(project: Project, configuration: CompilerConfiguration): Boolean
}

class CompilerConfiguration @CompilerConfiguration.Internals("Consider using `CompilerConfiguration.create()` from :cli-base module instead") constructor() {
    private val map: MutableMap<CompilerConfigurationKey<*>, Any> = LinkedHashMap()
    var isReadOnly = false

    operator fun <T : Any> get(key: CompilerConfigurationKey<T>): T? {
        @Suppress("UNCHECKED_CAST")
        return map[key] as T?
    }

    operator fun <T : Any> get(key: CompilerConfigurationKey<T>, defaultValue: T): T = this[key] ?: defaultValue

    fun getBoolean(key: CompilerConfigurationKey<Boolean>): Boolean = get(key, defaultValue = false)

    fun <T : Any> put(key: CompilerConfigurationKey<T>, value: T) {
        check(!isReadOnly) { "CompilerConfiguration is read-only" }
        map[key] = value
    }

    fun copy(): CompilerConfiguration {
        @OptIn(Internals::class)
        return CompilerConfiguration().also { it.map.putAll(map) }
    }

    companion object

    @RequiresOptIn(level = RequiresOptIn.Level.ERROR)
    annotation class Internals(val message: String)
}

class CompilerConfigurationKey<T : Any> private constructor(private val name: String) {
    companion object {
        fun <T : Any> create(name: String): CompilerConfigurationKey<T> = CompilerConfigurationKey(name)
    }
}

object CommonConfigurationKeys {
    @JvmField
    val PARSER_MODE = CompilerConfigurationKey.create<ParserMode>("PARSER_MODE")
    val EXTENSIONS_STORAGE = CompilerConfigurationKey.create<CompilerPluginRegistrar.ExtensionStorage>("EXTENSIONS_STORAGE")
}

object JVMConfigurationKeys {
    val SKIP_BODIES = CompilerConfigurationKey.create<Boolean>("SKIP_BODIES")
}

var CompilerConfiguration.parserMode: ParserMode
    get() = get(CommonConfigurationKeys.PARSER_MODE, ParserMode.LightTree)
    set(value) { put(CommonConfigurationKeys.PARSER_MODE, value) }

var CompilerConfiguration.skipBodies: Boolean
    get() = getBoolean(JVMConfigurationKeys.SKIP_BODIES)
    set(value) { put(JVMConfigurationKeys.SKIP_BODIES, value) }

@CompilerConfiguration.Internals("Consider using `CompilerConfiguration.Companion.create()` which registers default services")
fun CompilerConfiguration.registerExtensionStorage() {
    put(CommonConfigurationKeys.EXTENSIONS_STORAGE, CompilerPluginRegistrar.ExtensionStorage())
}

abstract class CompilerPluginRegistrar {
    class ExtensionStorage
}

enum class ParserMode(val treeBased: Boolean) {
    Psi(treeBased = false),
    LightTree(treeBased = true),
    KmpTree(treeBased = true);
}

val KAPT_OPTIONS = CompilerConfigurationKey.create<KaptOptions.Builder>("KAPT_OPTIONS")

class KaptOptions(val mode: AptMode) {
    class Builder(var mode: AptMode) {
        fun build(): KaptOptions = KaptOptions(mode)
    }
}

enum class AptMode {
    STUBS_AND_APT, STUBS_ONLY, APT_ONLY;

    val generateStubs get() = this != APT_ONLY
}

interface Project
class CompilerConfigurationBackedKaptLogger
fun interface Disposable {
    fun dispose()
}

object Disposer {
    fun newDisposable(name: String): Disposable = Disposable {}
}

fun disposeRootInWriteAction(disposable: Disposable) = disposable.dispose()

class KaptContextForStubGeneration(val configuration: CompilerConfiguration) : java.io.Closeable {
    override fun close() = Unit
}
