package examples.alwaystrue

internal fun <T> Sequence<T>.filterIndexedExample(
    predicate: (index: Int, T) -> Boolean
): Sequence<T> {
    return FilteringIndexedSequence(this, predicate)
}

internal class FilteringIndexedSequence<T>(
    private val sequence: Sequence<T>,
    private val predicate: (index: Int, T) -> Boolean
) : Sequence<T> {

    override fun iterator(): Iterator<T> = object : Iterator<T> {
        private val iterator = sequence.iterator()
        private var index = 0
        private var nextState: Int = SequenceIteratorState.UNDEFINED
        private var nextItem: T? = null

        private fun calcNext() {
            while (iterator.hasNext()) {
                val item = iterator.next()
                if (predicate(checkIndexOverflow(index++), item)) {
                    nextItem = item
                    nextState = SequenceIteratorState.READY
                    return
                }
            }
            nextState = SequenceIteratorState.DONE
        }

        override fun next(): T {
            if (nextState == SequenceIteratorState.UNDEFINED) calcNext()
            if (nextState == SequenceIteratorState.DONE) throw NoSuchElementException()
            val result = nextItem
            nextItem = null
            nextState = SequenceIteratorState.UNDEFINED
            @Suppress("UNCHECKED_CAST")
            return result as T
        }

        override fun hasNext(): Boolean {
            if (nextState == SequenceIteratorState.UNDEFINED) calcNext()
            return nextState == SequenceIteratorState.READY
        }
    }
}

private object SequenceIteratorState {
    const val UNDEFINED: Int = -1
    const val DONE: Int = 0
    const val READY: Int = 1
}

private fun checkIndexOverflow(index: Int): Int {
    if (index < 0) throw ArithmeticException("Index overflow has happened.")
    return index
}
