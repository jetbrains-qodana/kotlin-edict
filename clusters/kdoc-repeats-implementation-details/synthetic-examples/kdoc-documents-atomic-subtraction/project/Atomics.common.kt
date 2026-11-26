package kotlin.concurrent.atomics

annotation class SinceKotlin(val version: String)
annotation class ExperimentalAtomicApi
annotation class Synchronized

class AtomicInt(private var current: Int) {
    @Synchronized
    fun addAndFetch(delta: Int): Int {
        current += delta
        return current
    }
}

/**
 * Atomically subtracts the [given value][delta] from the current value of this [AtomicInt].
 *
 * @sample samples.concurrent.atomics.AtomicInt.minusAssign
 */
@SinceKotlin("2.1")
@ExperimentalAtomicApi
public operator fun AtomicInt.minusAssign(delta: Int): Unit { val ignored = this.addAndFetch(-delta) }