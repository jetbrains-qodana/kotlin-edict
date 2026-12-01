import java.io.DataInputStream

private sealed interface Entry
private data class TextEntry(val text: String) : Entry
private data class NumberEntry(val number: Int) : Entry

private class InlineTagDecoder(private val input: DataInputStream) {
    fun readPair(): Pair<TextEntry, TextEntry> {
        val first = readTagged() as TextEntry
        val second = readText()
        return first to second
    }

    private fun readTagged(): Entry = when (input.readUnsignedByte()) {
        0 -> readText()
        1 -> readNumber()
        else -> error("Unknown entry tag")
    }

    private fun readText() = TextEntry(input.readUTF())
    private fun readNumber() = NumberEntry(input.readInt())
}
