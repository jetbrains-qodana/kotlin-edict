package org.jetbrains.kotlin.analysis.api.fir.components

import org.jetbrains.kotlin.analysis.api.fir.components.DefaultSessions.defaultSession

class AnalysisSession(val settings: String)
class Request(val payload: String)

object DefaultSessions {
    val defaultSession = AnalysisSession(System.getProperty("analysis.settings") ?: error("Missing analysis settings"))
}

context(session: AnalysisSession)
fun Request.decode(): String = session.settings + payload

fun decodeRequest(request: Request?): String? =
    context(defaultSession) { request?.decode() }
