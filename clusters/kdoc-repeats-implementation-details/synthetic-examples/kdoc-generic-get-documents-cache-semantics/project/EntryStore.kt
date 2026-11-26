data class Entry(val value: String)

class EntryStore(private val memoizedEntries: Map<String, Entry>) {
    /** Returns the locally cached [Entry] for [key]. */
    fun get(key: String): Entry? = memoizedEntries[key]
}
