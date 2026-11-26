private data class CallableId(val callableName: String)
private open class FirCallableSymbol<T>(val name: String)
private class FirNamedFunctionSymbol(name: String) : FirCallableSymbol<Unit>(name)
private class KtFile(val isPhysical: Boolean, val symbols: List<FirCallableSymbol<*>>)
private class DeclarationProvider(private val files: Map<CallableId, List<KtFile>>) {
    fun getTopLevelCallableFiles(callableId: CallableId) = files[callableId].orEmpty()
}
private class FirCache<Key, Value> {
    private val entries = mutableMapOf<Key, Value>()
    fun getValue(key: Key, calculate: () -> Value): Value = entries.getOrPut(key, calculate)
}

private class SourceSymbolProvider(private val declarationProvider: DeclarationProvider) {
    private val functionCache = FirCache<CallableId, List<FirNamedFunctionSymbol>>()

    fun functions(callableId: CallableId, files: Collection<KtFile>?): List<FirNamedFunctionSymbol> =
        functionCache.getValue(callableId) { computeCallableSymbolsByCallableId(callableId, files) }

    /**
     * Locates all the callable symbols of required [TYPE] with the matching [callableId] within a specific set of files.
     * Uses the passed [context] files to avoid index access if available; falls back to the [declarationProvider] otherwise.
     *
     * To work correctly with the [FirCache], this function has to obey the following contract:
     *
     * It can be called with some [callableId] and a non-null [context] **if and only if** the returned value
     * is going to be the same for the `null` context.
     */
    private inline fun <reified TYPE : FirCallableSymbol<*>> computeCallableSymbolsByCallableId(
        callableId: CallableId,
        context: Collection<KtFile>?,
    ): List<TYPE> {
        require(context == null || context.all { it.isPhysical })
        val files = context ?: declarationProvider.getTopLevelCallableFiles(callableId)
        if (files.isEmpty()) return emptyList()
        return buildList {
            files.forEach { ktFile ->
                ktFile.symbols.filterIsInstance<TYPE>().filterTo(this) { it.name == callableId.callableName }
            }
        }
    }
}
