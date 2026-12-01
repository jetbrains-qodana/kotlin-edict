import java.io.DataInputStream

private sealed interface Entry
private data class TextEntry(val text: String) : Entry
private data class NumberEntry(val number: Int) : Entry

private class CloseableEntryPair(
    val first: TextEntry,
    val second: TextEntry,
    private val closeInput: () -> Unit,
) : AutoCloseable {
    override fun close() = closeInput()
}

private class TaggedEntryReader(private val input: DataInputStream) {
    fun readPair(): CloseableEntryPair =
        CloseableEntryPair(readTagged() as TextEntry, readText()) { input.close() }

    private fun readTagged(): Entry = withTag { tag ->
        when (tag) {
            0 -> readText()
            1 -> readNumber()
            else -> error("Unexpected entry tag: $tag")
        }
    }

    private fun <T> withTag(read: (Int) -> T): T = read(input.readUnsignedByte())
    private fun readText() = TextEntry(input.readUTF())
    private fun readNumber() = NumberEntry(input.readInt())
}
