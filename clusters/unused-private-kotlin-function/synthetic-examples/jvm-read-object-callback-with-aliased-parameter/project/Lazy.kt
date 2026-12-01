package kotlin

import kotlin.internal.ReadObjectParameterType
import kotlin.internal.throwReadObjectNotSupported

internal class UnsafeLazyImpl<out T>(override val value: T) : Lazy<T>, Serializable {
    override fun isInitialized(): Boolean = true

    private fun readObject(input: ReadObjectParameterType): Unit = throwReadObjectNotSupported()
}
