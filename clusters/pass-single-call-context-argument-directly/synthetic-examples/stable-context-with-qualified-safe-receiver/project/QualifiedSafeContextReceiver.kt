package edict.examples.contextpayload

class AnalysisSession(val protocol: String)
class Payload(val value: String)
class Request(val payload: Payload?)

context(session: AnalysisSession)
fun Payload.decode(): String = "${session.protocol}:$value"

fun decodeRequest(request: Request, session: AnalysisSession): String? =
    context(session) { request.payload?.decode() }
