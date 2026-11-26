@Deprecated("Use readTimeNanos instead", level = DeprecationLevel.ERROR)
fun getTimeNanos(): Long = 0L

object MonotonicTimeSource {
    @Suppress("DEPRECATION_ERROR")
    private val zero: Long = getTimeNanos()
}
