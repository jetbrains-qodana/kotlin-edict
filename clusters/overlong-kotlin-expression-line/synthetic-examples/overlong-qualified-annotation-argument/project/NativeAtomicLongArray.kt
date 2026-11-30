class NativeAtomicLongArray(private val values: LongArray) {
    @Deprecated("Use fetchAndAddAt(index: Int, delta: Long) instead.", ReplaceWith("this.fetchAndAddAt(index, delta)"), DeprecationLevel.ERROR)
    fun getAndAdd(index: Int, delta: Long): Long = fetchAndAddAt(index, delta)

    fun fetchAndAddAt(index: Int, delta: Long): Long {
        val previous = values[index]
        values[index] = previous + delta
        return previous
    }
}
