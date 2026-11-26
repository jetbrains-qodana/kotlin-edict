/**
 * Returns a [WrappedCharList] that wraps the original array.
 */
fun CharArray.asList(): WrappedCharList = WrappedCharList(this)

class WrappedCharList(private val source: CharArray) {
    val size: Int get() = source.size
    fun get(index: Int): Char = source[index]
}