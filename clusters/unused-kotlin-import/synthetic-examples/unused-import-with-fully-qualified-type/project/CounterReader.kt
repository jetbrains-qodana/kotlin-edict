import java.util.concurrent.atomic.AtomicInteger

fun readCounter(counter: java.util.concurrent.atomic.AtomicInteger): Int = counter.get()
