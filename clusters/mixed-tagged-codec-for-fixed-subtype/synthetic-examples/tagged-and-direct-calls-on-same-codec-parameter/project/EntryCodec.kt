import java.io.DataOutputStream

private sealed interface Entry
private data class TextEntry(val text: String) : Entry
private data class NumberEntry(val number: Int) : Entry

private class EntryCodec(private val output: DataOutputStream) {
    fun writeTagged(entry: Entry) {
        when (entry) {
            is TextEntry -> withTag(0) { writeText(entry) }
            is NumberEntry -> withTag(1) { writeNumber(entry) }
        }
    }

    fun writeText(entry: TextEntry) = output.writeUTF(entry.text)

    private fun writeNumber(entry: NumberEntry) = output.writeInt(entry.number)

    private fun withTag(tag: Int, write: () -> Unit) {
        output.writeByte(tag)
        write()
    }
}

private fun writePair(codec: EntryCodec, first: TextEntry, second: TextEntry) {
    codec.writeTagged(first)
    codec.writeText(second)
}
