package edict.examples.contextoverloadarity

class AnalysisSession(val prefix: String)
class RenderOptions(val uppercase: Boolean)

context(session: AnalysisSession)
fun render(input: String): String = session.prefix + input

fun render(input: String, session: AnalysisSession, options: RenderOptions): String =
    session.prefix + if (options.uppercase) input.uppercase() else input

fun renderInput(input: String, session: AnalysisSession): String =
    context(session) { render(input) }
