import java.io.DataOutput

/** First writes the byte length as a four-byte big-endian integer, then writes the payload, so a reader can delimit the frame. */
fun writeFrame(output: DataOutput, message: String) {
    val payload = message.encodeToByteArray()
    val length = payload.size
    output.writeInt(length)
    output.write(payload)
}
