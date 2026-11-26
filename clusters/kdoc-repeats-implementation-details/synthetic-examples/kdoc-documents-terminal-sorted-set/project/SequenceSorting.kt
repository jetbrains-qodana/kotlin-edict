/**
 * Returns a new [java.util.SortedSet] of all elements.
 *
 * Elements in the set returned are sorted according to the given [comparator].
 *
 * The operation is terminal.
 */
fun <T> Sequence<T>.toSortedSet(comparator: Comparator<in T>): java.util.SortedSet<T> {
    val result = java.util.TreeSet<T>(comparator)
    for (element in this) result.add(element)
    return result
}
