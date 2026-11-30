package edict.examples.nestedcodec

@RequiresOptIn
annotation class PreviewTransport

@RequiresOptIn
annotation class PreviewCodec

@PreviewTransport
interface Transport

@PreviewCodec
fun encodePreview(payload: String): String = payload

@OptIn(PreviewTransport::class)
class Endpoint : Transport {
    @OptIn(PreviewCodec::class)
    fun encode(payload: String): String {
        require(payload.isNotBlank())
        return encodePreview(payload)
    }
}
