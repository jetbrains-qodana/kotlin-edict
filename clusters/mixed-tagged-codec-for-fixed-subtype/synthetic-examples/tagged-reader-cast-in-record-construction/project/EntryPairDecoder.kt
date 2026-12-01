import java.io.DataInputStream

private sealed interface Entry
private data class TextEntry(val text: String) : Entry
private data class NumberEntry(val number: Int) : Entry
private data class EntryPair(val first: TextEntry, val second: TextEntry)

private class EntryPairDecoder(private val input: DataInputStream) {
    fun readPair(): EntryPair {
        return EntryPair(
            readTagged() as TextEntry,
            readText(),
        )
    }

    private fun readTagged(): Entry = withTag { tag ->
        when (tag) {
            0 -> readText()
            1 -> readNumber()
            else -> error("Unknown entry tag")
        }
    }

    private fun <Result> withTag(read: (Int) -> Result): Result = read(input.readUnsignedByte())
    private fun readText() = TextEntry(input.readUTF())
    private fun readNumber() = NumberEntry(input.readInt())
}
