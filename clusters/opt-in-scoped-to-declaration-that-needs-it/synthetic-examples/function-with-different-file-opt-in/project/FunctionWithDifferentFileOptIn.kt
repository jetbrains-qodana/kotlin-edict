@file:OptIn(PreviewTracing::class)

package edict.examples.fileoptintracing

@RequiresOptIn
annotation class PreviewTracing

@RequiresOptIn
annotation class PreviewCodec

@PreviewTracing
fun tracePreview(message: String) = println(message)

@PreviewCodec
fun encodePreview(payload: String): String = payload

@OptIn(PreviewCodec::class)
fun encode(payload: String): String {
    tracePreview("Encoding payload")
    return encodePreview(payload)
}
