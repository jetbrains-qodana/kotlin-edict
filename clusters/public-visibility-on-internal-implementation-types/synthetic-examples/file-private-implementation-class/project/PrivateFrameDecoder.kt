package example.transport.impl

private class FrameDecoderImpl {
    fun decode(frame: String): String = frame.trim()
}

fun decodeFrame(frame: String): String = FrameDecoderImpl().decode(frame)
