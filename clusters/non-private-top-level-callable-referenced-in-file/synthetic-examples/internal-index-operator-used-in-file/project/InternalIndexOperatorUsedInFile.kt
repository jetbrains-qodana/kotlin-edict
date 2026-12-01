package sample

class Table(private val values: List<String>) {
    fun valueAt(index: Int): String = values[index]
}

internal operator fun Table.get(index: Int): String = valueAt(index)

fun first(table: Table): String = table[0]
