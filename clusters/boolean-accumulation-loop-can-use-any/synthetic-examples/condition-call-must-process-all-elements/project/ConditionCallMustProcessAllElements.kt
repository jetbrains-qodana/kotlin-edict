class AccumulatingCollection<T> {
    private val stored = mutableListOf<T>()

    fun add(element: T): Boolean = stored.add(element)

    fun addAll(elements: Iterable<T>): Boolean {
        var modified = false
        for (element in elements) {
            if (add(element)) modified = true
        }
        return modified
    }
}
