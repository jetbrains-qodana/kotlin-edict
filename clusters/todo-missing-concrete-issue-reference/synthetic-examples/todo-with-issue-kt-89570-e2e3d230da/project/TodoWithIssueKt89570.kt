private const val ENGINE_KEY = "kotlin.script.engine"
private const val STATE_KEY = "kotlin.script.state"

private class ReducedScriptContext {
    val engineScope: MutableMap<String, Any> = mutableMapOf()
}

private class ReducedScriptEngine {
    fun createBindings(): MutableMap<String, Any> = mutableMapOf(ENGINE_KEY to this)

    private fun createState(): Any = Any()

    fun getCurrentState(context: ReducedScriptContext): Any =
        context.engineScope.getOrPut(STATE_KEY) {
            // TODO(KT-89570): createBindings is not called when the default context is created, so the engine key is missing there.
            context.engineScope[ENGINE_KEY] = this
            createState()
        }
}
