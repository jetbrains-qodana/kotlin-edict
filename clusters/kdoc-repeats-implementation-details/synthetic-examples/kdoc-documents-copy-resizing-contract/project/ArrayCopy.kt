/**
 * Returns a new array which is a copy of the original array, resized to the given [newSize].
 * The copy is either truncated or padded at the end with zero values if necessary.
 *
 * - If [newSize] is less than the size of the original array, the copy is truncated to [newSize].
 * - If [newSize] is greater than the size of the original array, extra elements are filled with zero values.
 */
fun copyArray(values: IntArray, newSize: Int): IntArray {
    val copy = IntArray(newSize)
    var index = 0
    while (index < values.size && index < newSize) {
        copy[index] = values[index]
        index++
    }
    return copy
}
