import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import org.jetbrains.kotlin.cli.common.arguments.CommonCompilerArguments
import org.jetbrains.kotlin.cli.common.arguments.K2JSCompilerArguments
import java.nio.file.Path
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.reflect.KClass
import kotlin.reflect.jvm.jvmName

internal class JsKlibCompilationOperationImpl private constructor(
    override val options: Options = Options(JsKlibCompilationOperation::class),
    override val sources: List<Path>,
    override val destination: Path,
    compilerArguments: JsArgumentsImpl = JsArgumentsImpl(),
    private val compilerVersion: String,
) : BaseCompilationOperationImpl<JsArgumentsImpl, K2JSCompilerArguments>(compilerArguments),
    JsKlibCompilationOperation, JsKlibCompilationOperation.Builder,
    DeepCopyable<JsKlibCompilationOperationImpl> {
    constructor(
        sources: List<Path>,
        destination: Path,
        compilerArguments: JsArgumentsImpl = JsArgumentsImpl(),
        compilerVersion: String,
    ) : this(
        options = Options(JsKlibCompilationOperation::class),
        sources = sources,
        destination = destination,
        compilerArguments = compilerArguments,
        compilerVersion = compilerVersion,
    ) {
        initializeOptions(this::class, options)
    }

    override fun toBuilder(): JsKlibCompilationOperation.Builder = deepCopy()

    override fun deepCopy(): JsKlibCompilationOperationImpl {
        return JsKlibCompilationOperationImpl(
            options.deepCopy(),
            sources,
            destination,
            compilerArguments.deepCopy(),
            compilerVersion
        ).also { it.copyFrom(this) }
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
    internal var enableClassloaderCache: Boolean = true

    internal open fun copyFrom(other: BuildOperationImpl<R>) {
        metricsCollector = other.metricsCollector
        kgpMetricsCollector = other.kgpMetricsCollector
        kgpMetricsCollectorOut = other.kgpMetricsCollectorOut
        enableClassloaderCache = other.enableClassloaderCache
    }
}

@OptIn(ExperimentalAtomicApi::class)
internal abstract class CancellableBuildOperationImpl<R> : BuildOperationImpl<R>(), CancellableBuildOperation<R>

internal abstract class BaseCompilationOperationImpl<BtaCompilerArgs : CommonCompilerArgumentsImpl, CompilerArgs : CommonCompilerArguments>(
    override val compilerArguments: BtaCompilerArgs,
) : CancellableBuildOperationImpl<CompilationResult>(), BaseCompilationOperation, BaseCompilationOperation.Builder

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
