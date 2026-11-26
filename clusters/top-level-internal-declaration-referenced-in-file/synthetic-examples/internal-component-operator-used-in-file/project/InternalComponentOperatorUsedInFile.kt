package sample

class PairBox(val first: String, val second: String)

internal operator fun PairBox.component1(): String = first
private operator fun PairBox.component2(): String = second

fun firstValue(box: PairBox): String {
    val (first, ignored) = box
    return first
}
