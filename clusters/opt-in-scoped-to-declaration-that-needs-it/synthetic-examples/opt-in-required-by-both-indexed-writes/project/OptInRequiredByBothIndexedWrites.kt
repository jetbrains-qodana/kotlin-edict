package edict.examples.indexedcounterwrites

@RequiresOptIn
annotation class PreviewCounterWrite

class Counters(private val values: IntArray) {
    operator fun get(slot: Int): Int = values[slot]

    @PreviewCounterWrite
    operator fun set(slot: Int, value: Int) {
        values[slot] = value
    }
}

@OptIn(PreviewCounterWrite::class)
fun updateCounters(counters: Counters, resetSlot: Int, activeSlot: Int) {
    counters[resetSlot] = 0
    counters[activeSlot]++
}
