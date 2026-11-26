class ByteArrayOutputStream(val estimatedSize: Int) {
    fun toByteArray(): ByteArray = ByteArray(estimatedSize)
}
class InputStream {
    fun available(): Int = 0
    fun copyTo(output: ByteArrayOutputStream) = Unit
}

private const val DEFAULT_BUFFER_SIZE: Int = 8192

/**
 * Reads this stream completely into a byte array.
 *
 * **Note**: It is the caller's responsibility to close this stream.
 */
fun InputStream.readBytes(estimatedSize: Int = DEFAULT_BUFFER_SIZE): ByteArray {
    val buffer = ByteArrayOutputStream(maxOf(estimatedSize, this.available()))
    copyTo(buffer)
    return buffer.toByteArray()
}

/**
 * Reads this stream completely into a byte array.
 *
 * **Note**: It is the caller's responsibility to close this stream.
 */
fun InputStream.readBytes(): ByteArray {
    val buffer = ByteArrayOutputStream(maxOf(DEFAULT_BUFFER_SIZE, this.available()))
    copyTo(buffer)
    return buffer.toByteArray()
}
