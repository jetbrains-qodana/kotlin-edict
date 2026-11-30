package edict.examples.contexttrailinglambda

class AnalysisSession(val prefix: String)

context(session: AnalysisSession)
fun render(content: () -> String): String = session.prefix + content()

fun renderInput(input: String, session: AnalysisSession): String =
    context(session) { render { input } }
