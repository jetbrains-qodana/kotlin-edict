package edict.examples.platformcontextread

import java.util.concurrent.atomic.AtomicReference

class AnalysisSession(val prefix: String)
class SessionDefaults(val session: AnalysisSession)
class Request(val payload: String)

context(session: AnalysisSession)
fun Request.decode(): String = session.prefix + payload

fun decodeRequest(currentDefaults: AtomicReference<SessionDefaults>, request: Request?): String? {
    val defaults = currentDefaults.get()
    return context(defaults.session) { request?.decode() }
}
