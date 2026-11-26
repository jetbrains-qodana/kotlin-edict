package sample

class Counter(val value: Int)

internal operator fun Counter.plus(other: Counter): Counter = Counter(value + other.value)

fun combine(a: Counter, b: Counter): Counter = a + b
