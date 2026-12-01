import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import org.jetbrains.kotlin.cli.common.arguments.CommonCompilerArguments
import org.jetbrains.kotlin.cli.common.arguments.K2JSCompilerArguments
import java.nio.file.Path
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.reflect.KClass
import kotlin.reflect.jvm.jvmName

internal class JsKlibCompilationOperationImpl : BaseCompilationOperationImpl<JsArgumentsImpl, K2JSCompilerArguments>,
    JsKlibCompilationOperation, JsKlibCompilationOperation.Builder,
    DeepCopyable<JsKlibCompilationOperationImpl> {
    override val options: Options
    override val sources: List<Path>
    override val destination: Path
    override val compilerArguments: JsArgumentsImpl
    private val compilerVersion: String

    private constructor(other: JsKlibCompilationOperationImpl) : super(other) {
        options = other.options.deepCopy()
        sources = other.sources.toList()
        destination = other.destination
        compilerArguments = other.compilerArguments.deepCopy()
        compilerVersion = other.compilerVersion
    }

    constructor(
        sources: List<Path>,
        destination: Path,
        compilerArguments: JsArgumentsImpl = JsArgumentsImpl(),
        compilerVersion: String,
    ) : super() {
        this.options = Options(JsKlibCompilationOperation::class)
        this.sources = sources
        this.destination = destination
        this.compilerArguments = compilerArguments
        this.compilerVersion = compilerVersion
        initializeOptions(this::class, options)
    }

    override fun toBuilder(): JsKlibCompilationOperation.Builder = deepCopy()

    override fun deepCopy(): JsKlibCompilationOperationImpl {
        return JsKlibCompilationOperationImpl(this)
    }

    override fun build(): JsKlibCompilationOperation = deepCopy()
}

internal interface DeepCopyable<out T> {
    fun deepCopy(): T
}

interface BuildOperation<R> {
    interface Builder
}

interface CancellableBuildOperation<R> : BuildOperation<R>
interface CompilationResult
interface BtaSerializable
interface BuildMetricsCollector
interface CompilerLookupTracker
interface IcEventCollector
interface CompilerMessageRenderer
internal object DefaultCompilerMessageRenderer : CompilerMessageRenderer

interface JvmCompilationOperation {
    enum class CompilerArgumentsLogLevel { ERROR, WARNING, INFO, DEBUG }
}

interface BaseCompilationOperation : BuildOperation<CompilationResult> {
    interface Builder : BuildOperation.Builder {
        val compilerArguments: CompilerArgumentsBuilder
        fun build(): BaseCompilationOperation
    }
}

interface CompilerArgumentsBuilder
interface JsCompilerKlibArguments {
    interface Builder : CompilerArgumentsBuilder
}

interface JsKlibCompilationOperation : BaseCompilationOperation, CancellableBuildOperation<CompilationResult> {
    val sources: List<Path>
    val destination: Path
    val compilerArguments: JsCompilerKlibArguments
    fun toBuilder(): Builder

    interface Builder : BaseCompilationOperation.Builder {
        val sources: List<Path>
        val destination: Path
        override val compilerArguments: JsCompilerKlibArguments.Builder
        override fun build(): JsKlibCompilationOperation
    }
}

@OptIn(ExperimentalAtomicApi::class)
@Serializable
internal abstract class BuildOperationImpl<R> : BuildOperation<R>, BuildOperation.Builder, BtaSerializable {
    protected constructor() : super()

    protected constructor(other: BuildOperationImpl<R>) {
        metricsCollector = other.metricsCollector
        kgpMetricsCollector = other.kgpMetricsCollector
        kgpMetricsCollectorOut = other.kgpMetricsCollectorOut
        enableClassloaderCache = other.enableClassloaderCache
    }

    protected abstract val options: Options

    @Transient
    internal var metricsCollector: BuildMetricsCollector? = null
        set(value) {
            hasMetricsCollector = value != null
            field = value
        }

    private var hasMetricsCollector = false
    internal var kgpMetricsCollector: Boolean = false
    internal var kgpMetricsCollectorOut: ByteArray? = null
    internal var enableClassloaderCache: Boolean = false

    @Transient
    open val compilerMessageRenderer: CompilerMessageRenderer = DefaultCompilerMessageRenderer
}

@OptIn(ExperimentalAtomicApi::class)
@Serializable
internal abstract class CancellableBuildOperationImpl<R> : BuildOperationImpl<R>, CancellableBuildOperation<R> {
    protected constructor() : super()
    protected constructor(other: CancellableBuildOperationImpl<R>) : super(other)
}

@Serializable
internal abstract class BaseCompilationOperationImpl<BtaCompilerArgs : CommonCompilerArgumentsImpl, CompilerArgs : CommonCompilerArguments> :
    CancellableBuildOperationImpl<CompilationResult>, BaseCompilationOperation, BaseCompilationOperation.Builder {
    protected constructor() : super()

    protected constructor(other: BaseCompilationOperationImpl<BtaCompilerArgs, CompilerArgs>) : super(other) {
        lookupTracker = other.lookupTracker
        compilerArgumentsLogLevel = other.compilerArgumentsLogLevel
        compilerMessageRenderer = other.compilerMessageRenderer
        generateCompilerRefIndex = other.generateCompilerRefIndex
        icEventCollector = other.icEventCollector
    }

    abstract override val compilerArguments: BtaCompilerArgs

    @Transient
    var lookupTracker: CompilerLookupTracker? = null
        set(value) {
            hasLookupTracker = value != null
            field = value
        }

    private var hasLookupTracker: Boolean = false
    internal var compilerArgumentsLogLevel: JvmCompilationOperation.CompilerArgumentsLogLevel = JvmCompilationOperation.CompilerArgumentsLogLevel.DEBUG

    @Transient
    override var compilerMessageRenderer: CompilerMessageRenderer = DefaultCompilerMessageRenderer

    internal var generateCompilerRefIndex: Boolean = false

    var icEventCollector: IcEventCollector? = null
        set(value) {
            hasIcEventCollector = value != null
            field = value
        }

    private var hasIcEventCollector: Boolean = false
}

internal abstract class CommonCompilerArgumentsImpl : CompilerArgumentsBuilder
internal abstract class CommonJsAndWasmArgumentsImpl : CommonCompilerArgumentsImpl()

@Serializable
internal class JsArgumentsImpl() : CommonJsAndWasmArgumentsImpl(), JsCompilerKlibArguments,
    JsCompilerKlibArguments.Builder, DeepCopyable<JsArgumentsImpl> {
    internal var useUnknownInsteadAny: Boolean = false

    override fun deepCopy(): JsArgumentsImpl = JsArgumentsImpl().also { newArgs ->
        newArgs.useUnknownInsteadAny = useUnknownInsteadAny
    }
}

@ConsistentCopyVisibility
internal data class Options private constructor(
    private val optionsName: String,
    private val optionsMap: MutableMap<String, Any?> = mutableMapOf(),
) : DeepCopyable<Options>, Iterable<Map.Entry<String, Any?>> {
    constructor(typeForName: KClass<*>) : this(typeForName.qualifiedName ?: typeForName.jvmName)

    override fun deepCopy(): Options {
        return Options(optionsName).also { newOptions ->
            newOptions.optionsMap.putAll(optionsMap.entries.map {
                it.key to when (val value = it.value) {
                    is DeepCopyable<*> -> value.deepCopy()
                    else -> value
                }
            })
        }
    }

    override fun iterator(): Iterator<Map.Entry<String, Any?>> = optionsMap.entries.iterator()
}

@Suppress("UNUSED_PARAMETER")
internal fun initializeOptions(klazz: KClass<*>, options: Options) {}
