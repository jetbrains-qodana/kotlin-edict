package example.transport

interface FrameDecoder {
    fun decode(frame: String): String
}

class FrameDecoderImpl : FrameDecoder {
    override fun decode(frame: String): String = frame.trim()
}
