package sample

import kotlin.reflect.KProperty

class Holder

internal operator fun Holder.getValue(thisRef: Any?, property: KProperty<*>): String = "value"

private val holder = Holder()

fun read(): String {
    val value by holder
    return value
}
