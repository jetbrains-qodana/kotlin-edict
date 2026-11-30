package edict.examples.contextcomputedarg

class AnalysisSession(val prefix: String)

context(session: AnalysisSession)
fun renderName(name: String): String = session.prefix + name

fun renderInput(input: String, session: AnalysisSession): String =
    context(session) { renderName("[$input]") }
