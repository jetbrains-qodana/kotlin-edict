package edict.examples.arraycheck

private fun FirNamedFunctionSymbol.isArrayOfFunction(): Boolean {
    return callableId in ArrayFqNames.ARRAY_OF_CALLABLE_IDS
}

fun FirFunctionCall.isArrayOfCall(): Boolean {
    val symbol = (calleeReference as? FirResolvedNamedReference)?.resolvedSymbol as? FirNamedFunctionSymbol ?: return false
    return symbol.isArrayOfFunction()
}

data class CallableId(val packageName: String, val callableName: String)
interface FirBasedSymbol
class FirNamedFunctionSymbol(val callableId: CallableId) : FirBasedSymbol
interface FirNamedReference
class FirResolvedNamedReference(val resolvedSymbol: FirBasedSymbol) : FirNamedReference
class FirFunctionCall(val calleeReference: FirNamedReference)

object ArrayFqNames {
    val ARRAY_OF_CALLABLE_IDS: Set<CallableId> = setOf(CallableId("kotlin", "arrayOf"))
}
