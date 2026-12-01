import java.nio.ByteBuffer

private sealed interface Field
private data class IntField(val value: Int) : Field
private data class LongField(val value: Long) : Field

private class SizeBasedFieldReader(private val input: ByteBuffer) {
    fun readCompactPair(): Pair<IntField, IntField> {
        val first = readFieldByRecordSize() as IntField
        val second = readIntField()
        return first to second
    }

    private fun readFieldByRecordSize(): Field = when (input.remaining()) {
        8 -> readIntField()
        12 -> readLongField()
        else -> error("Unexpected record size")
    }

    private fun readIntField() = IntField(input.getInt())
    private fun readLongField() = LongField(input.getLong())
}
