/**
 * Reverses elements in the list in-place.
 */
public fun <T> MutableList<T>.reverse(): Unit {
    val midPoint = (size / 2) - 1
    if (midPoint < 0) return
    var reverseIndex = size - 1
    for (index in 0..midPoint) {
        val value = this[index]
        this[index] = this[reverseIndex]
        this[reverseIndex] = value
        reverseIndex--
    }
}
