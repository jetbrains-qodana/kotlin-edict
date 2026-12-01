import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlin.concurrent.atomics.ExperimentalAtomicApi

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

interface BuildOperation<R> {
    class Option<V> internal constructor(val id: String)

    operator fun <V> get(key: Option<V>): V

    interface Builder {
        operator fun <V> get(key: Option<V>): V
        operator fun <V> set(key: Option<V>, value: V)
    }
}

interface CancellableBuildOperation<R> : BuildOperation<R> {
    fun cancel() {
        error("Cancellation is supported from compiler version 2.3.20.")
    }
}

interface BtaSerializable
internal class Options

interface BuildMetricsCollector {
    enum class ValueType { BYTES, NUMBER, NANOSECONDS, MILLISECONDS, TIME, ATTRIBUTE }

    fun collectMetric(name: String, type: ValueType, value: Long)
}
